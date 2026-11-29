<#
.SYNOPSIS
    SplitPay - smoke test de l'architecture Eureka + API Gateway.

.DESCRIPTION
    Verifie automatiquement, dans l'ordre :
      1. Eureka repond, et ne s'auto-enregistre pas
      2. Les services attendus sont enregistres
      3. La gateway est UP et a charge toutes ses routes
      4. Le routage (route explicite + route auto-decouverte)
      5. Le CORS pour le front-end (preflight + reponse reelle)
      6. L'identite (en-tete X-Dev-User) et les regles RBAC
      7. MS2..MS8 : route declaree mais service absent -> 503 (et non 404)

    Le script ne demarre rien : il constate l'etat de la plateforme.
    Ordre de demarrage attendu :
      1) eureka-server   2) services metier   3) api-gateway   4) front-end

.PARAMETER Eureka
    URL de base du serveur Eureka. Defaut : http://localhost:8761

.PARAMETER Gateway
    URL de base de l'API Gateway. Defaut : http://localhost:8080
    Si le port 8080 est pris, choisir un port libre VERIFIE (par exemple 18080).
    Eviter 8090 : sous Windows ce port est deja tenu par le processus systeme
    WsToastNotification, qui repond 501 Not Implemented a toutes les requetes.

.PARAMETER Origin
    Origine du front-end Angular. Defaut : http://localhost:4200

.EXAMPLE
    .\smoke-test.ps1

.EXAMPLE
    .\smoke-test.ps1 -Gateway http://localhost:18080

.NOTES
    Code de sortie : 0 = tout passe, 1 = au moins un echec,
                     2 = Eureka injoignable, 3 = cible Gateway invalide.
    Pour tester le front-end de bout en bout : useMockData = false dans
    Frontend/src/environments/environment.ts, puis recharger le navigateur.
#>
[CmdletBinding()]
param(
    [string]$Eureka    = 'http://localhost:8761',
    [string]$Gateway   = 'http://localhost:8080',
    [string]$Origin    = 'http://localhost:4200',
    [string]$DevUser   = 'dev-alice',
    [string]$AdminUser = 'dev-admin',
    # Identifiant de dev-alice (jeu de donnees de development, DevUserFilter).
    [string]$UserId    = '11111111-1111-1111-1111-111111111111'
)

$ErrorActionPreference = 'Continue'
$ProgressPreference    = 'SilentlyContinue'

$results = New-Object System.Collections.ArrayList

function Add-Check {
    param([string]$Name, [string]$Expected, [string]$Actual)

    $status = 'FAIL'
    $colour = 'Red'
    if ($Expected -eq $Actual) { $status = 'PASS'; $colour = 'Green' }

    [void]$results.Add([pscustomobject]@{
        Check    = $Name
        Expected = $Expected
        Actual   = $Actual
        Status   = $status
    })
    Write-Host ("  [{0}] {1} (attendu {2} / obtenu {3})" -f $status, $Name, $Expected, $Actual) -ForegroundColor $colour
}

function Get-Status {
    param([string]$Url, [hashtable]$Headers = @{}, [string]$Method = 'GET')
    try {
        $resp = Invoke-WebRequest -UseBasicParsing -Uri $Url -Headers $Headers -Method $Method -TimeoutSec 20
        return [string][int]$resp.StatusCode
    } catch {
        $r = $_.Exception.Response
        if ($null -ne $r) { return [string][int]$r.StatusCode }
        return 'ERR'
    }
}

function Get-Json {
    param([string]$Url, [hashtable]$Headers = @{})
    $h = @{ Accept = 'application/json' }
    foreach ($k in $Headers.Keys) { $h[$k] = $Headers[$k] }
    return Invoke-RestMethod -Uri $Url -Headers $h -TimeoutSec 20
}

Write-Host ''
Write-Host '=================================================' -ForegroundColor White
Write-Host ' SplitPay - smoke test Eureka + API Gateway' -ForegroundColor White
Write-Host (" Eureka  : {0}" -f $Eureka) -ForegroundColor Gray
Write-Host (" Gateway : {0}" -f $Gateway) -ForegroundColor Gray
Write-Host '=================================================' -ForegroundColor White

# ---------------------------------------------------------------------------
# 0. Preflight : la cible est-elle bien NOTRE passerelle ?
#    Un port tenu par un autre programme renvoie des codes trompeurs
#    (ex. sur Windows, 8090 est tenu par WsToastNotification -> 501 partout),
#    ce qui produirait des dizaines d'echecs incomprehensibles plus bas.
# ---------------------------------------------------------------------------
Write-Host ''
Write-Host '== 0. Preflight ==' -ForegroundColor Cyan

$gatewayProbe = $null
try {
    $probe = Get-Json "$Gateway/actuator/health"
    if ($null -ne $probe.status) { $gatewayProbe = $probe.status }
} catch { }

if ($null -eq $gatewayProbe) {
    Write-Host ("  {0} ne se comporte pas comme une API Gateway Spring Boot." -f $Gateway) -ForegroundColor Red
    Write-Host '  Causes possibles :' -ForegroundColor Yellow
    Write-Host '    - la gateway n est pas demarree (3e etape de l ordre de demarrage) ;' -ForegroundColor Yellow
    Write-Host '    - le port est tenu par un autre programme. Sous Windows, le port 8090' -ForegroundColor Yellow
    Write-Host '      appartient a WsToastNotification, qui repond 501 a toute requete.' -ForegroundColor Yellow
    Write-Host '  -> relancez sans -Gateway (defaut http://localhost:8080),' -ForegroundColor Yellow
    Write-Host '     ou avec un port libre verifie (par exemple 18080).' -ForegroundColor Yellow
    exit 3
}

Write-Host ("  [OK] API Gateway detectee sur {0} (status={1})" -f $Gateway, $gatewayProbe) -ForegroundColor Green

# ---------------------------------------------------------------------------
# 1. Eureka : disponibilite + contenu de l'annuaire
# ---------------------------------------------------------------------------
Write-Host ''
Write-Host ("== 1. Eureka Server ({0}) ==" -f $Eureka) -ForegroundColor Cyan

try {
    $registry = Get-Json "$Eureka/eureka/apps"
} catch {
    Write-Host ("  Eureka injoignable : {0}" -f $_.Exception.Message) -ForegroundColor Red
    Write-Host '  -> demarrez eureka-server (port 8761) avant de lancer ce script.' -ForegroundColor Yellow
    exit 2
}

$apps     = @($registry.applications.application) | Where-Object { $null -ne $_ }
$appNames = @($apps | ForEach-Object { $_.name })

Write-Host ("  applications enregistrees : {0}" -f ($appNames -join ', ')) -ForegroundColor Gray
foreach ($a in $apps) {
    $insts = @($a.instance) | Where-Object { $null -ne $_ }
    foreach ($i in $insts) {
        Write-Host ("    - {0,-16} {1}:{2} [{3}]" -f $a.name, $i.ipAddr, $i.port.'$', $i.status) -ForegroundColor Gray
    }
}

Add-Check 'Eureka: endpoint /eureka/apps accessible'  '200'   (Get-Status "$Eureka/eureka/apps")
Add-Check 'Eureka: USER-SERVICE enregistre'           'True'  ([string]($appNames -contains 'USER-SERVICE'))
Add-Check 'Eureka: API-GATEWAY enregistre'            'True'  ([string]($appNames -contains 'API-GATEWAY'))
Add-Check 'Eureka: ne s auto-enregistre pas'          'False' ([string]($appNames -contains 'EUREKA-SERVER'))

# ---------------------------------------------------------------------------
# 2. Gateway : sante + table de routage
# ---------------------------------------------------------------------------
Write-Host ''
Write-Host ("== 2. API Gateway ({0}) ==" -f $Gateway) -ForegroundColor Cyan

Add-Check 'Gateway: /actuator/health' '200' (Get-Status "$Gateway/actuator/health")

$routeIds = @()
try {
    $routeIds = @(@(Get-Json "$Gateway/actuator/gateway/routes") | ForEach-Object { $_.route_id })
} catch {
    Write-Host ("  /actuator/gateway/routes illisible : {0}" -f $_.Exception.Message) -ForegroundColor Red
    Write-Host '  (verifier management.endpoint.gateway.access=read-only)' -ForegroundColor Yellow
}
Add-Check 'Gateway: /actuator/gateway/routes expose' 'True' ([string]($routeIds.Count -gt 0))

$expectedRoutes = @(
    'account-service', 'wallet-service', 'expense-service', 'settlement-service',
    'recurring-service', 'savings-service', 'fraud-service', 'notification-service'
)
foreach ($rid in $expectedRoutes) {
    Add-Check ("Gateway: route '{0}' chargee" -f $rid) 'True' ([string]($routeIds -contains $rid))
}

# ---------------------------------------------------------------------------
# 3. Routage
# ---------------------------------------------------------------------------
Write-Host ''
Write-Host '== 3. Routage via la gateway ==' -ForegroundColor Cyan

$devHeader = @{ 'X-Dev-User' = $DevUser }

Add-Check 'Route explicite   GET /api/users/me'                 '200' (Get-Status "$Gateway/api/users/me" $devHeader)
Add-Check 'Auto-decouverte  GET /user-service/api/users/me'     '200' (Get-Status "$Gateway/user-service/api/users/me" $devHeader)
Add-Check 'Pas de route fourre-tout (inconnu -> 404)'           '404' (Get-Status "$Gateway/api/inexistant" $devHeader)

# ---------------------------------------------------------------------------
# 4. CORS (front-end Angular)
# ---------------------------------------------------------------------------
Write-Host ''
Write-Host ("== 4. CORS pour {0} ==" -f $Origin) -ForegroundColor Cyan

$preflightGet = @{
    Origin                           = $Origin
    'Access-Control-Request-Method'  = 'GET'
    'Access-Control-Request-Headers' = 'Content-Type,X-Dev-User'
}
$preflightPost = @{
    Origin                           = $Origin
    'Access-Control-Request-Method'  = 'POST'
    'Access-Control-Request-Headers' = 'Content-Type'
}

Add-Check 'Preflight OPTIONS /api/users/me' '200' (Get-Status "$Gateway/api/users/me" $preflightGet 'OPTIONS')
Add-Check 'Preflight OPTIONS /api/groups'   '200' (Get-Status "$Gateway/api/groups"   $preflightPost 'OPTIONS')

try {
    $resp = Invoke-WebRequest -UseBasicParsing -Uri "$Gateway/api/users/me" `
        -Headers @{ 'X-Dev-User' = $DevUser; Origin = $Origin } -TimeoutSec 20
    Add-Check 'Reponse reelle: Access-Control-Allow-Origin'      $Origin ([string]$resp.Headers['Access-Control-Allow-Origin'])
    Add-Check 'Reponse reelle: Access-Control-Allow-Credentials' 'true'  ([string]$resp.Headers['Access-Control-Allow-Credentials'])
} catch {
    Add-Check 'Reponse reelle: en-tetes CORS' 'lisibles' ("erreur: {0}" -f $_.Exception.Message)
}

# ---------------------------------------------------------------------------
# 5. Identite + RBAC (profil dev : X-Dev-User remplace le jeton Keycloak)
# ---------------------------------------------------------------------------
Write-Host ''
Write-Host '== 5. Identite et RBAC (profil dev) ==' -ForegroundColor Cyan

Add-Check 'GET /api/users/me sans en-tete (identite par defaut)' '200' (Get-Status "$Gateway/api/users/me")
Add-Check ("GET /api/users/me en tant que {0}" -f $DevUser)      '200' (Get-Status "$Gateway/api/users/me" @{ 'X-Dev-User' = $DevUser })
Add-Check ("GET /api/users/{{id}} en tant que {0} (ADMIN)" -f $AdminUser) '200' (Get-Status "$Gateway/api/users/$UserId" @{ 'X-Dev-User' = $AdminUser })
Add-Check ("GET /api/users/{{id}} en tant que {0} (STUDENT -> 403)" -f $DevUser) '403' (Get-Status "$Gateway/api/users/$UserId" @{ 'X-Dev-User' = $DevUser })

# ---------------------------------------------------------------------------
# 6. MS2..MS8 : route declaree, service pas encore construit -> 503
# ---------------------------------------------------------------------------
Write-Host ''
Write-Host '== 6. MS2..MS8 : route declaree, service absent -> 503 ==' -ForegroundColor Cyan

$notBuilt = @(
    @{ Path = '/api/wallets/ping';       Svc = 'WALLET-SERVICE' }
    @{ Path = '/api/expenses/ping';      Svc = 'EXPENSE-SERVICE' }
    @{ Path = '/api/debts/ping';         Svc = 'SETTLEMENT-SERVICE' }
    @{ Path = '/api/recurring/ping';     Svc = 'RECURRING-SERVICE' }
    @{ Path = '/api/savings/ping';       Svc = 'SAVINGS-SERVICE' }
    @{ Path = '/api/fraud/ping';         Svc = 'FRAUD-SERVICE' }
    @{ Path = '/api/notifications/ping'; Svc = 'NOTIFICATION-SERVICE' }
)
foreach ($item in $notBuilt) {
    Add-Check ("Route {0} -> {1}" -f $item.Path, $item.Svc) '503' (Get-Status "$Gateway$($item.Path)" $devHeader)
}

# ---------------------------------------------------------------------------
# Resume
# ---------------------------------------------------------------------------
Write-Host ''
Write-Host '== Resume ==' -ForegroundColor Cyan
$results | Format-Table Check, Expected, Actual, Status -AutoSize | Out-Host

$passed = @($results | Where-Object { $_.Status -eq 'PASS' })
$failed = @($results | Where-Object { $_.Status -eq 'FAIL' })

Write-Host ("{0} PASS / {1} FAIL sur {2} tests" -f $passed.Count, $failed.Count, $results.Count) -ForegroundColor White

if ($failed.Count -gt 0) {
    Write-Host ''
    Write-Host 'Echecs :' -ForegroundColor Red
    foreach ($f in $failed) {
        Write-Host ("  - {0} (attendu {1}, obtenu {2})" -f $f.Check, $f.Expected, $f.Actual) -ForegroundColor Red
    }
    exit 1
}

Write-Host ''
Write-Host 'Tous les tests passent.' -ForegroundColor Green
exit 0
