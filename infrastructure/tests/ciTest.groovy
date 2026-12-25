// Run with Groovy from the repository root. No Docker or Jenkins calls are made.
def shell = new GroovyShell()
for (def target in ['dev', 'prod']) {
    shell.parse(new File("infrastructure/Jenkinsfile.${target}"))
}

def ci = shell.parse(new File('infrastructure/ci.groovy'))
def commands = []
def preparation = []
def batches = []
def ids = [:]
def names = ci.applicationNames()
def modules = new File('backend/pom.xml').text.findAll(/<module>(.*?)<\/module>/) { match, name -> name }
modules = modules.findAll { !it.startsWith('libraries/') }
assert names.sort(false) == (modules + ['frontend','keycloak']).sort(false)

ci.binding.variables.putAll([
    env: [TARGET_ENV: 'dev', IMAGE_TAG: 'abcdef012345'],
    parallel: { branches ->
        batches << branches.size()
        branches.values().each { it.call() }
    },
    pwd: { 'workspace' },
    usernamePassword: { it },
    lock: { opts, run -> run() },
    dir: { path, run -> run() },
    withCredentials: { creds, run -> run() },
    withEnv: { vars, run -> run() },
    powershell: { command -> preparation << command },
    deleteDir: { -> },
    echo: { message -> },
    error: { message -> throw new IllegalStateException(message) },
    bat: { command ->
        if (command instanceof Map) {
            assert command.script.startsWith('@docker image inspect')
            return ids[command.script.tokenize().last()]
        }
        commands << command.toString()
    }
])

names.eachWithIndex { name, i -> ids[ci.imageRef(name)] = 'sha256:' + i.toString() * 64 }
ci.scanDependencies()
assert preparation == ['& ../infrastructure/prepare-trivy-maven.ps1 -Archive maven.zip']
def fs = commands.first()
assert fs.contains('unzip -q /scan/.dependency-scan/maven.zip -d /root/.m2/repository && exec trivy fs ')
assert fs.contains('--severity HIGH,CRITICAL --exit-code 0 --offline-scan --parallel 2 --timeout 30m')
assert !fs.contains('%USERPROFILE%')
assert fs.contains('--skip-dirs .dependency-scan ')
new File('backend').eachFileRecurse { file ->
    if (file.name == 'pom.xml' && !file.path.tokenize('/\\').contains('target')) {
        def module = file.parent.replace('\\', '/')
        assert fs.contains("--skip-dirs ${module}/target ")
    }
}
commands.clear()
ci.buildImages()
assert batches == [2, 2, 2, 1]
assert commands.count { it.endsWith(' backend/keycloak') } == 1
assert commands.count { it.contains('--target verified') } == modules.size()
assert commands.count { it.endsWith(' frontend') } == 1
modules.each { module ->
    assert commands.any { it.contains("--build-arg SERVICE=${module} -t ${ci.imageRef(module)} backend") }
}

// Two tags for one image must produce one scan but two pushes.
ids[ci.imageRef('payment-simulator')] = ids[ci.imageRef('customer-service')]
def scanned = ci.scanImages()
assert scanned.keySet().toList() == names
assert commands.count { it.startsWith('docker image save') } == 6
assert commands.count { it.contains('--input image.tar') && it.contains('--exit-code 0') } == 6
ci.pushImages(scanned)
assert commands.findAll { it.startsWith('docker push') } == names.collect { 'docker push ' + ci.imageRef(it) }

ci.env.TARGET_ENV = 'prod'
ci.env.NEXUSBANK_IMAGE_PARALLELISM = '1'
commands.clear()
batches.clear()
ci.buildImages()
assert batches == [1, 1, 1, 1, 1, 1, 1]
ci.scanDependencies()
ci.scanImages()
assert commands.count { it.contains('--exit-code 1') } == 7
ids[ci.imageRef('frontend')] = 'sha256:' + 'a' * 64
try {
    ci.pushImages(scanned)
    assert false : 'Changed tag should stop publication'
} catch (IllegalStateException failure) {
    assert failure.message.contains('Image changed')
}
assert !commands.any { it.startsWith('docker push') }

// A tag can change while waiting for a registry retry.
def image = ci.imageRef('customer-service')
def originalBat = ci.binding.variables.bat
ci.binding.variables.sleep = { opts -> ids[image] = 'sha256:' + 'b' * 64 }
ci.binding.variables.bat = { command ->
    def result = originalBat(command)
    if (command.toString() == 'docker push ' + image) {
        throw new IOException('Simulated registry failure')
    }
    result
}
try {
    ci.pushImage(image, scanned['customer-service'])
    assert false : 'Retry should reject the changed tag'
} catch (IllegalStateException failure) {
    assert failure.message.contains('Image changed')
}
assert commands.count { it.startsWith('docker push') } == 1
println 'Pipeline helper tests passed'
