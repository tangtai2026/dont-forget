<#
.SYNOPSIS
把技术规格文档发布为 GitHub issue，或更新已有 issue 的正文。

.DESCRIPTION
优先使用 GitHub CLI (gh)；未安装 gh 时，改用 GitHub 接口，此时需要提供访问令牌。
未指定 -Repo 时，从当前仓库的 origin 远程地址中读取。

.PARAMETER Repo
仓库名，格式为“所有者/仓库名”。

.PARAMETER Title
issue 的标题。未指定时使用规格文档的一级标题。

.PARAMETER Update
要更新正文的已有 issue 编号。未指定时新建 issue。

.PARAMETER Token
GitHub 访问令牌。未指定时读取环境变量 GITHUB_TOKEN。

.EXAMPLE
.\scripts\publish-spec.ps1 -Repo owner/repo

.EXAMPLE
.\scripts\publish-spec.ps1 -Repo owner/repo -Update 12
#>
param(
    [string]$Repo,
    [string]$Title,
    [int]$Update = 0,
    [string]$Token = $env:GITHUB_TOKEN
)

$ErrorActionPreference = 'Stop'

$specPath = Join-Path $PSScriptRoot '..\docs\spec.md'
if (-not (Test-Path $specPath)) {
    throw "找不到规格文档: $specPath"
}
$body = Get-Content -Raw -Encoding UTF8 $specPath

if (-not $Repo) {
    $remote = git -C $PSScriptRoot remote get-url origin 2>$null
    if (-not $remote) {
        throw '未指定 -Repo，且当前目录没有名为 origin 的 Git 远程仓库。'
    }
    $Repo = ($remote -replace '^.*github\.com[:/]', '') -replace '\.git$', ''
}

if (-not $Title) {
    $Title = ([regex]::Match($body, '(?m)^#\s+(.+)$')).Groups[1].Value.Trim()
}
if (-not $Title) {
    $Title = '技术规格文档'
}

# 刚安装 GitHub CLI 时，当前终端的 PATH 可能尚未包含它。
if (-not (Get-Command gh -ErrorAction SilentlyContinue) -and (Test-Path 'C:\Program Files\GitHub CLI\gh.exe')) {
    $env:PATH = "C:\Program Files\GitHub CLI;$env:PATH"
}

if (Get-Command gh -ErrorAction SilentlyContinue) {
    if ($Update -gt 0) {
        gh issue edit $Update --repo $Repo --title $Title --body-file $specPath
        if ($LASTEXITCODE -ne 0) { throw 'gh issue edit 执行失败。' }
        $number = $Update
    }
    else {
        $url = gh issue create --repo $Repo --title $Title --body-file $specPath
        if ($LASTEXITCODE -ne 0) { throw 'gh issue create 执行失败。' }
        $number = ($url -split '/')[-1]
    }
}
else {
    if (-not $Token) {
        throw '未安装 GitHub CLI。请安装并登录 gh，或设置环境变量 GITHUB_TOKEN 后重试。'
    }
    $headers = @{
        Authorization  = "Bearer $Token"
        Accept         = 'application/vnd.github+json'
        'X-GitHub-Api-Version' = '2022-11-28'
    }
    $json = @{ title = $Title; body = $body } | ConvertTo-Json
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($json)

    if ($Update -gt 0) {
        $uri = "https://api.github.com/repos/$Repo/issues/$Update"
        Invoke-RestMethod -Method Patch -Uri $uri -Headers $headers -ContentType 'application/json; charset=utf-8' -Body $bytes | Out-Null
        $number = $Update
    }
    else {
        $uri = "https://api.github.com/repos/$Repo/issues"
        $response = Invoke-RestMethod -Method Post -Uri $uri -Headers $headers -ContentType 'application/json; charset=utf-8' -Body $bytes
        $number = $response.number
    }
}

Write-Output "已发布: https://github.com/$Repo/issues/$number"
