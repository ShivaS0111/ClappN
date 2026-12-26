[CmdletBinding(SupportsShouldProcess)]
param(
    [Parameter(Mandatory)][uri]$BaseUrl,
    [Parameter(Mandatory)][securestring]$AdminToken,
    [long]$BusinessId,
    [string]$OwnerName = 'Kaashi',
    [string]$OwnerEmail = 'kaashi@clapp.com',
    [string]$OwnerPhone = '9988123456',
    [securestring]$OwnerPassword
)

$ErrorActionPreference = 'Stop'
if ($BaseUrl.Scheme -ne 'https' -and ($BaseUrl.Scheme -ne 'http' -or -not $BaseUrl.IsLoopback)) {
    throw 'Use HTTPS or a loopback HTTP URL.'
}
$root = $BaseUrl.AbsoluteUri.TrimEnd('/')

function Invoke-Clapp {
    param([string]$Method, [string]$Path, [hashtable]$Body)
    $request = @{
        Uri = "$root$Path"
        Method = $Method
        Authentication = 'Bearer'
        Token = $AdminToken
        TimeoutSec = 30
        MaximumRedirection = 0
    }
    if ($Method -eq 'POST') {
        $request.ContentType = 'application/json'
        $request.Body = $Body | ConvertTo-Json -Depth 5
    }
    if ($BaseUrl.Scheme -eq 'http') { $request.AllowUnencryptedAuthentication = $true }
    try {
        $response = Invoke-RestMethod @request
    } catch {
        throw "Clapp request failed ($Method $Path). Check backend availability and admin permissions."
    }
    if (-not $response.success) { throw "Clapp rejected $Method $Path." }
    $response.data
}

$salon = @(Invoke-Clapp GET '/api/business-type/list' | Where-Object { $_.businessName -eq 'Spa & Salon' })
if ($salon.Count -ne 1) { throw 'Expected one Spa & Salon business type in Clapp.' }

if ($BusinessId -gt 0) {
    $business = Invoke-Clapp GET "/api/business/$BusinessId"
} else {
    $found = @(Invoke-Clapp POST '/api/business/search' @{ keyword = 'Express Saloons' } |
        Where-Object { $_.businessName -eq 'Express Saloons' })
    if ($found.Count -gt 1) { throw 'Multiple Express Saloons records matched. Supply the intended business ID.' }
    if ($found.Count -eq 1) {
        $business = $found[0]
    } elseif ($PSCmdlet.ShouldProcess($root, 'Create Express Saloons and provision its owner')) {
        if ($null -eq $OwnerPassword) {
            $OwnerPassword = Read-Host 'Temporary Express Saloons owner password' -AsSecureString
        }
        $business = Invoke-Clapp POST '/api/business' @{
            businessName = 'Express Saloons'
            description = 'Multi-branch salon and beauty retail business in Hyderabad'
            status = 1
            ownerName = $OwnerName
            ownerEmail = $OwnerEmail
            ownerPhone = $OwnerPhone
            ownerPassword = [System.Net.NetworkCredential]::new('', $OwnerPassword).Password
        }
    } else {
        return
    }
}
if ($business.businessName -ne 'Express Saloons' -or $business.id -le 0) {
    throw 'The business response did not identify Express Saloons.'
}
$BusinessId = $business.id
$branches = @(
    @{ storeName = 'Express Saloon @ Hitech City'; address = 'Hitech City, Hyderabad, Telangana, India - 500081' }
    @{ storeName = 'Express Saloon @ Banjara Hills'; address = 'Banjara Hills, Hyderabad, Telangana, India - 500034' }
)
$existing = @(Invoke-Clapp GET "/api/stores/list/$BusinessId")
foreach ($branch in $branches) {
    $matches = @($existing | Where-Object { $_.storeName -eq $branch.storeName })
    if ($matches.Count -gt 1) { throw "Multiple stores matched $($branch.storeName)." }
    if ($matches.Count -eq 0 -and $PSCmdlet.ShouldProcess($branch.storeName, 'Create store')) {
        $branch.businessId = $BusinessId
        $branch.businessType = $salon[0].id
        $branch.countryCode = 'IN'
        $branch.status = 1
        Invoke-Clapp POST '/api/stores' $branch | Out-Null
    }
}
$targetStores = @(Invoke-Clapp GET "/api/stores/list/$BusinessId" |
    Where-Object { $_.storeName -in $branches.storeName })
if ($targetStores.Count -ne $branches.Count) {
    if ($WhatIfPreference) { return }
    throw 'Both Express Saloons branches must exist before assigning services.'
}

$serviceGroups = [ordered]@{
    'Hair Services' = @(
        'Haircut', 'Hair styling', 'Hair wash', 'Hair blow-dry', 'Hair spa',
        'Hair smoothening', 'Hair straightening', 'Hair keratin treatment',
        'Hair botox treatment', 'Hair rebonding', 'Hair coloring', 'Global hair color',
        'Root touch-up', 'Highlights', 'Balayage', 'Hair repair treatment', 'Anti-dandruff treatment'
    )
    'Skin & Facial Services' = @(
        'Basic facial', 'Advanced facial', 'Cleanup', 'Deep cleansing', 'Hydrating facial',
        'Anti-aging facial', 'Acne treatment facial', 'Skin polishing', 'Face de-tan',
        'Face bleach', 'Face masks and skin treatments'
    )
    'Grooming Services' = @(
        'Beard trimming', 'Beard styling', 'Shaving', 'Mustache trimming',
        'Head massage', 'Hairline grooming', 'Eyebrow trimming'
    )
    'Waxing & Threading' = @(
        'Full arms waxing', 'Half arms waxing', 'Full legs waxing', 'Half legs waxing',
        'Underarm waxing', 'Full body waxing', 'Face waxing', 'Eyebrow threading',
        'Upper lip threading', 'Forehead threading', 'Full face threading'
    )
    'Manicure & Pedicure' = @(
        'Basic manicure', 'Premium manicure', 'Spa manicure', 'Basic pedicure',
        'Premium pedicure', 'Spa pedicure', 'Nail shaping', 'Nail care'
    )
}

$catalog = @(Invoke-Clapp GET "/api/business-service/listByBusiness/$BusinessId")
$requiredIds = [System.Collections.Generic.List[long]]::new()
foreach ($group in $serviceGroups.Keys) {
    foreach ($name in $serviceGroups[$group]) {
        $records = @($catalog | Where-Object { $_.name -eq $name })
        if ($records.Count -gt 1) { throw "Multiple catalog services matched $name." }
        if ($records.Count -eq 1) {
            $service = $records[0]
            if ($service.status -ne 1) { throw "Existing catalog service is inactive: $name." }
        } elseif ($PSCmdlet.ShouldProcess($name, 'Create Express Saloons catalog service')) {
            $service = Invoke-Clapp POST '/api/business-service' @{
                name = $name
                desc = $group
                businessId = $BusinessId
                businessTypeId = $salon[0].id
                visitLocation = 'STORE'
                status = 1
            }
        } else {
            continue
        }
        if ($service.id -le 0 -or $service.businessId -ne $BusinessId) {
            throw "Service response did not identify an Express Saloons service: $name."
        }
        $requiredIds.Add($service.id)
        if ($PSCmdlet.ShouldProcess($name, 'Assign to both Express Saloons branches')) {
            Invoke-Clapp POST '/api/store-service/assign' @{
                businessId = $BusinessId
                catalogItemId = $service.id
                storeIds = @($targetStores.id)
                aliasName = $name
                description = $group
                status = 1
            } | Out-Null
        }
    }
}

if ($WhatIfPreference) { return }
foreach ($store in $targetStores) {
    $activeIds = @(Invoke-Clapp GET "/api/store-service/store/$($store.id)" |
        Where-Object { $_.status -eq 1 } | ForEach-Object businessServiceId)
    $missingIds = @($requiredIds | Where-Object { $_ -notin $activeIds })
    if ($missingIds.Count) {
        throw "$($store.storeName) has $($missingIds.Count) missing or inactive service offerings."
    }
    [pscustomobject]@{
        BusinessId = $BusinessId
        StoreId = $store.id
        StoreName = $store.storeName
        Address = $store.address
        ActiveServiceCount = $requiredIds.Count
    }
}
