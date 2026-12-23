$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$jar = 'node_modules/openapi-7.17.0.jar'
if (!(Test-Path $jar)) {
  Invoke-WebRequest -UseBasicParsing -Uri 'https://repo.maven.apache.org/maven2/org/openapitools/openapi-generator-cli/7.17.0/openapi-generator-cli-7.17.0.jar' -OutFile $jar
}
if ((Get-FileHash $jar).Hash -ne '25D6BD8273DD2BE99979D544B62EA43F0CE1975F1AA582678B5093D1E7FCFCE8') {
  throw 'Unexpected generator checksum'
}
java -jar $jar generate -g typescript-angular -i sample-api.yaml -o node_modules/.cache/nb-openapi --additional-properties 'ngVersion=22.3.0,providedIn=root,hideGenerationTimestamp=true'
if ($LASTEXITCODE) { throw 'Generation failed' }
foreach ($folder in '', 'api', 'model') {
  $target = "projects/generated/$folder"
  New-Item -ItemType Directory -Force $target | Out-Null
  Copy-Item "node_modules/.cache/nb-openapi/$folder/*.ts" -Destination $target
}
& ./node_modules/.bin/prettier.cmd --write 'projects/generated/**/*.ts'
if ($LASTEXITCODE) { throw 'Formatting failed' }
