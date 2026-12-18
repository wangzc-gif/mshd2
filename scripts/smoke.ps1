param(
    [string]$BaseUrl = "http://127.0.0.1:8080"
)

$ErrorActionPreference = "Stop"
$failures = 0

function Assert-True {
    param(
        [bool]$Condition,
        [string]$Message
    )
    if ($Condition) {
        Write-Host "[PASS] $Message" -ForegroundColor Green
    } else {
        Write-Host "[FAIL] $Message" -ForegroundColor Red
        $script:failures++
    }
}

function Login {
    param(
        [string]$Username,
        [string]$Password
    )
    $session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $body = @{ username = $Username; password = $Password } | ConvertTo-Json -Compress
    $result = Invoke-RestMethod -Uri "$BaseUrl/api/auth/login" -Method Post -ContentType "application/json" -Body $body -WebSession $session
    Assert-True ($result.user.username -eq $Username) "登录账号 $Username"
    return $session
}

try {
    $health = Invoke-RestMethod -Uri "$BaseUrl/actuator/health"
    Assert-True ($health.status -eq "UP") "健康检查 /actuator/health"

    $index = Invoke-WebRequest -Uri "$BaseUrl/" -UseBasicParsing
    Assert-True ($index.StatusCode -eq 200 -and $index.Content -match "MSHD") "首页静态资源"

    $admin = Login -Username "admin" -Password "admin123"

    $dashboard = Invoke-RestMethod -Uri "$BaseUrl/api/dashboard" -WebSession $admin
    Assert-True ($dashboard.totals.records -gt 0) "态势总览返回记录数：$($dashboard.totals.records)"
    Assert-True ($dashboard.byProvince.Count -gt 0) "态势总览返回省份分布"
    Assert-True ($dashboard.byCategory.Count -gt 0) "态势总览返回灾情分类"

    $records = Invoke-RestMethod -Uri "$BaseUrl/api/records?page=1&size=5" -WebSession $admin
    Assert-True ($records.total -gt 0 -and $records.items.Count -gt 0) "数据列表分页"

    $sampleId = "632626200206202105220204001010302001"
    $detail = Invoke-RestMethod -Uri "$BaseUrl/api/records/$sampleId" -WebSession $admin
    Assert-True ($detail.sourceCode -eq "101" -and $detail.carrierCode -eq "0" -and $detail.disasterCode -eq "302001") "单条详情解码字段"

    $history = Invoke-RestMethod -Uri "$BaseUrl/api/records/$sampleId/history" -WebSession $admin
    Assert-True ($history.items.Count -ge 1) "全周期历史接口"

    $decoded = Invoke-RestMethod -Uri "$BaseUrl/api/codec/decode" -Method Post -ContentType "application/json" -Body (@{ id = $sampleId } | ConvertTo-Json -Compress) -WebSession $admin
    Assert-True ($decoded.sourceCode -eq "101" -and $decoded.carrierCode -eq "0" -and $decoded.disasterCode -eq "302001" -and $decoded.eventTime -like "2021-05-22T02:04*") "编码解码接口"

    $encoded = Invoke-RestMethod -Uri "$BaseUrl/api/codec/encode" -Method Post -ContentType "application/json" -Body (@{ geoCode = "632626200206"; eventTime = "2021-05-22T02:04"; sourceCode = "101"; carrierCode = "0"; disasterCode = "302001" } | ConvertTo-Json -Compress) -WebSession $admin
    Assert-True ($encoded.id -eq $sampleId) "编码生成接口"

    $badCode = $null
    try {
        Invoke-RestMethod -Uri "$BaseUrl/api/codec/decode" -Method Post -ContentType "application/json" -Body '{"id":"12345"}' -WebSession $admin | Out-Null
    } catch {
        $badCode = $_.Exception.Response.StatusCode.value__
    }
    Assert-True ($badCode -eq 400) "非法编码返回 400"

    $requester = Login -Username "requester" -Password "requester123"
    $apiData = Invoke-RestMethod -Uri "$BaseUrl/api/v1/records?page=1&size=2" -Headers @{ "X-API-Key" = "mshd2_requester_demo_key_2026" }
    Assert-True ($apiData.total -gt 0) "API Key 查询接口"

    $unauthorized = $null
    try {
        Invoke-RestMethod -Uri "$BaseUrl/api/v1/records?page=1&size=1" -Headers @{ "X-API-Key" = "bad-key" } | Out-Null
    } catch {
        $unauthorized = $_.Exception.Response.StatusCode.value__
    }
    Assert-True ($unauthorized -eq 401) "错误 API Key 返回 401"

    $forbidden = $null
    try {
        Invoke-RestMethod -Uri "$BaseUrl/api/retention" -WebSession $requester | Out-Null
    } catch {
        $forbidden = $_.Exception.Response.StatusCode.value__
    }
    Assert-True ($forbidden -eq 403) "请求方访问生命周期接口返回 403"

    if ($failures -eq 0) {
        Write-Host "`nSMOKE OK" -ForegroundColor Green
        exit 0
    } else {
        Write-Host "`nSMOKE FAILED: $failures check(s)" -ForegroundColor Red
        exit 1
    }
} catch {
    Write-Host "SMOKE ERROR: $($_.Exception.Message)" -ForegroundColor Red
    if ($_.ErrorDetails) {
        Write-Host $_.ErrorDetails.Message
    }
    exit 1
}


