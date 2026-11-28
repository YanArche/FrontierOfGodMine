param(
    [Parameter(Mandatory=$true)][int]$Build,
    [string]$Version,
    [string]$AndroidApk
)
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot)
$public=Get-PfxCertificate -FilePath launcher/release.cer
$cert=Get-Item "Cert:/CurrentUser/My/$($public.Thumbprint)"
if($Build -lt 1){throw 'Build must be positive.'}
if($AndroidApk){
    $apk=Get-Item -LiteralPath $AndroidApk
    $manifest=[ordered]@{product='woidwatch-android';build=$Build;package='win.noboredgames.woidwatch.debug';sha256=(Get-FileHash -LiteralPath $apk.FullName).Hash.ToLowerInvariant();bytes=$apk.Length}
    $output="$pwd/android/stable.json"
}else{
    if($Version -notmatch '^\d+\.\d+\.\d+$'){throw 'Desktop releases require -Version major.minor.patch.'}
    $file=Get-Item dist/woidwatch.jar
    $manifest=[ordered]@{product='woidwatch-launcher';build=$Build;version=$Version;sha256=(Get-FileHash $file.FullName).Hash.ToLowerInvariant();bytes=$file.Length}
    $output="$pwd/launcher/stable.json"
}
$bytes=[Text.Encoding]::UTF8.GetBytes(($manifest|ConvertTo-Json -Compress))
$key=[Security.Cryptography.X509Certificates.RSACertificateExtensions]::GetRSAPrivateKey($cert)
try{
 $sig=$key.SignData($bytes,[Security.Cryptography.HashAlgorithmName]::SHA256,[Security.Cryptography.RSASignaturePadding]::Pkcs1)
 $out=@{manifest=[Convert]::ToBase64String($bytes);signature=[Convert]::ToBase64String($sig)}|ConvertTo-Json
 [IO.File]::WriteAllText($output,$out,[Text.UTF8Encoding]::new($false))
}finally{$key.Dispose()}
