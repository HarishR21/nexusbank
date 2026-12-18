// The frontend image contains both Angular portals. All other entries are Maven modules.
def applicationNames() {
    return ['frontend', 'api-gateway', 'core-banking-service',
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
    env.TEST_PROJECT = 'nb-test-' + powershell(
        returnStdout: true, script: '[guid]::NewGuid().ToString()'
    ).trim()
    try {
        powershell '''
            $ErrorActionPreference = 'Stop'
            $env:DB_PASSWORD = [guid]::NewGuid().ToString()
            $env:DB_USERNAME = 'nexusbank'
            $env:SPRING_PROFILES_ACTIVE = 'test'
            # PostgreSQL may reject the Windows JVM's legacy Asia/Calcutta alias.
            $env:JAVA_TOOL_OPTIONS = "$env:JAVA_TOOL_OPTIONS -Duser.timezone=UTC".Trim()
            $compose = @('compose','-p',$env:TEST_PROJECT,'-f','infrastructure/compose.test.yml')
            docker @compose up -d --wait --wait-timeout 90
            if ($LASTEXITCODE) { throw 'Test database failed to start' }
            $endpoint = docker @compose port postgres 5432
            if ($LASTEXITCODE -or !$endpoint) { throw 'Missing test database port' }
            $env:DB_URL = "jdbc:postgresql://$endpoint/nexusbank_test"
            Set-Location backend
            # Use the same persistent agent repository mounted by scanDependencies.
            & ./mvnw.cmd -B "-Dmaven.repo.local=$env:USERPROFILE/.m2/repository" clean verify
            exit $LASTEXITCODE
        '''
    } finally {
        bat 'set "DB_PASSWORD=unused" && docker compose -p %TEST_PROJECT% -f infrastructure/compose.test.yml down -v'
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
    def mavenMount = target == 'fs' ?
        '--mount "type=bind,source=%USERPROFILE%/.m2/repository,target=/root/.m2/repository,readonly" ' : ''

    // Development reports vulnerabilities without failing.
    // Other environments enforce HIGH and CRITICAL vulnerability gates.
    def exitCode = env.TARGET_ENV == 'dev' ? '0' : '1'

    lock(resource: cache) {
        bat('docker run --rm -v "%CD%:/scan:ro" -w /scan ' +
            mavenMount +
            "-v ${cache}:/root/.cache/trivy " +
            "aquasec/trivy:0.77.0 ${target} --no-progress --scanners vuln --severity HIGH,CRITICAL --exit-code ${exitCode} ${options}")
    }
}

def scanDependencies() {
    // Scan dependency manifests here. The image scan covers the packaged application.
    def excluded = ['.git', 'backend/target', 'frontend/node_modules',
                    'frontend/.angular', 'frontend/coverage', 'frontend/dist']
    for (def service in applicationNames()) {
        if (service != 'frontend') {
            excluded.add("backend/${service}/target")
        }
    }
    def flags = excluded.collect { "--skip-dirs ${it}" }.join(' ')
    runTrivy('fs', "--offline-scan --timeout 15m ${flags} .")
}

def buildImages() {
    inBatches('Build') { service ->
        if (service == 'frontend') {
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
