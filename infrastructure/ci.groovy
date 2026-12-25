// The two gateways share one image. Keycloak packages its own provider.
def applicationNames() {
    return ['frontend', 'keycloak', 'api-gateway', 'core-banking-service',
            'customer-service', 'notification-service', 'payment-simulator']
}

String imageRef(String service) {
    return "harishr21/nexusbank-${service}:${env.IMAGE_TAG}"
}

// Limit concurrent Docker work on the shared 8 GB host.
def inBatches(String action, Closure work) {
    def setting = env.NEXUSBANK_IMAGE_PARALLELISM ?: '2'
    if (!(setting in ['1', '2'])) {
        error 'NEXUSBANK_IMAGE_PARALLELISM must be 1 or 2'
    }
    int limit = setting.toInteger()
    def services = applicationNames()
    for (int start = 0; start < services.size(); start += limit) {
        def branches = [:]
        for (int i = start; i < start + limit && i < services.size(); i++) {
            def service = services[i]
            branches[action + ' ' + service] = { work(service) }
        }
        parallel branches
    }
}

def backendTests() {
    try {
        powershell '& ./infrastructure/verify-backend.ps1'
    } finally {
        junit 'backend/**/target/surefire-reports/TEST-*.xml'
        archiveArtifacts artifacts: 'backend/**/target/site/jacoco/**', allowEmptyArchive: true
    }
}

def frontendTests() {
    dir('frontend') {
        bat 'npm.cmd ci'
        try {
            for (def portal in ['customer-portal', 'employee-portal']) {
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE', catchInterruptions: false) {
                    bat "npm.cmd test -- ${portal} --watch=false --coverage --reporters=junit --output-file=coverage/${portal}/junit.xml"
                }
            }
            if (currentBuild.currentResult == 'FAILURE') {
                error 'Portal tests failed'
            }
        } finally {
            junit 'coverage/*/junit.xml'
            archiveArtifacts 'coverage/**'
        }
    }
}

def runTrivy(String target, String options) {
    def cache = "nexusbank-trivy-${env.TARGET_ENV}"

    // Development reports vulnerabilities without failing.
    // Other environments enforce HIGH and CRITICAL vulnerability gates.
    def exitCode = env.TARGET_ENV == 'dev' ? '0' : '1'

    lock(resource: cache) {
        def docker = 'docker run --rm -v "%CD%:/scan:ro" -w /scan ' + "-v ${cache}:/root/.cache/trivy "
        def image = 'aquasec/trivy:0.77.0'
        def args = "${target} --no-progress --scanners vuln --severity HIGH,CRITICAL --exit-code ${exitCode} ${options}"
        if (target == 'fs') {
            bat(docker + "--entrypoint /bin/sh ${image} -ec \"" +
                'mkdir -p /root/.m2/repository && unzip -q /scan/.dependency-scan/maven.zip -d /root/.m2/repository && ' +
                "exec trivy ${args}\"")
        } else {
            bat(docker + image + ' ' + args)
        }
    }
}

def scanDependencies() {
    // Scan dependency manifests here. The image scan covers the packaged application.
    def excluded = ['.git', '.dependency-scan', 'backend/target', 'backend/libraries/common-web/target',
                    'backend/libraries/common-security/target', 'backend/keycloak/providers/email-otp/target', 'frontend/node_modules',
                    'frontend/.angular', 'frontend/coverage', 'frontend/dist']
    for (def service in applicationNames()) {
        if (service != 'frontend') {
            excluded.add("backend/${service}/target")
        }
    }
    def flags = excluded.collect { "--skip-dirs ${it}" }.join(' ')
    try {
        dir('.dependency-scan') {
            powershell '& ../infrastructure/prepare-trivy-maven.ps1 -Archive maven.zip'
        }
        runTrivy('fs', "--offline-scan --parallel 2 --timeout 30m ${flags} .")
    } finally {
        dir('.dependency-scan') { deleteDir() }
    }
}

def buildImages() {
    inBatches('Build') { service ->
        if (service == 'keycloak') {
            bat "docker build --pull -t ${imageRef(service)} backend/keycloak"
        } else if (service == 'frontend') {
            bat "docker build --pull -t ${imageRef(service)} frontend"
        } else {
            bat "docker build --pull --target verified --build-arg SERVICE=${service} -t ${imageRef(service)} backend"
        }
    }
}

String localImageId(String image) {
    def id = bat(returnStdout: true, script: "@docker image inspect --format \"{{.Id}}\" ${image}").trim()
    if (!(id ==~ /sha256:[a-f0-9]{64}/)) {
        error "Cannot identify local image ${image}"
    }
    return id
}

def scanImages() {
    // Deduplicate only complete images in this build. Trivy caches shared layers.
    def scanned = [:]
    def verified = [:]
    dir('.image-scan') {
        try {
            for (def service in applicationNames()) {
                def id = localImageId(imageRef(service))
                if (scanned.containsKey(id)) {
                    echo "Reusing ${scanned[id]} scan for ${service} (${id})"
                } else {
                    echo "Scanning ${service} (${id})"
                    bat "docker image save -o image.tar ${id}"
                    runTrivy('image', '--timeout 25m --input image.tar')
                    scanned[id] = service
                }
                verified[service] = id
            }
        } finally {
            deleteDir()
        }
    }
    return verified
}

def pushImage(String image, String scannedId) {
    int maxAttempts = 3

    for (int attempt = 1; attempt <= maxAttempts; attempt++) {
        if (localImageId(image) != scannedId) {
            error "Image changed after scanning: ${image}"
        }
        try {
            bat "docker push ${image}"
            return
        } catch (Exception e) {
            if (attempt == maxAttempts) {
                throw e
            }

            int delay = 20 * attempt
            echo "Docker push failed for ${image}. Retrying in ${delay}s (attempt ${attempt + 1}/${maxAttempts})..."
            sleep time: delay, unit: 'SECONDS'
        }
    }
}

def pushImages(Map verified) {
    // Keep Docker login state separate across concurrent branch jobs.
    withEnv(["DOCKER_CONFIG=${pwd()}/.docker-publish"]) {
        try {
            withCredentials([usernamePassword(credentialsId: 'dockerhub-credentials',
                usernameVariable: 'DH_USER', passwordVariable: 'DH_TOKEN')]) {
                powershell '''
                    # Prevent Windows PowerShell from prefixing Docker stdin with a UTF-8 BOM.
                    [Console]::InputEncoding = [System.Text.UTF8Encoding]::new($false)
                    $OutputEncoding = [System.Text.UTF8Encoding]::new($false)
                    $env:DH_TOKEN | docker login --username $env:DH_USER --password-stdin
                    exit $LASTEXITCODE
                '''
            }

            inBatches('Push') { service ->
                pushImage(imageRef(service), verified[service])
            }

        } finally {
            bat 'docker logout'
        }
    }
}

return this
