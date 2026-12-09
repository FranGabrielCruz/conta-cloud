param(
 [Parameter(Mandatory=$true)][string]$OfficialExe,
 [Parameter(Mandatory=$true)][string]$Manifest,
 [Parameter(Mandatory=$true)][string]$Report
)
$ErrorActionPreference='Stop'
$ProgressPreference='SilentlyContinue'
# Windows PowerShell / .NET Framework: invokes the unchanged official parser in an unshown form.
# No installer, Show(), Application.Run(), upload or submission is performed.
$assembly=[Reflection.Assembly]::LoadFrom((Resolve-Path -LiteralPath $OfficialExe))
$type=$assembly.GetType('DGII.PreValidado.frm_Verified',$true)
$flags=[Reflection.BindingFlags]'Public,NonPublic,Static,Instance'
$directory=Split-Path -Parent (Resolve-Path -LiteralPath $Manifest)
$cases=Get-Content -Raw -LiteralPath $Manifest | ConvertFrom-Json
$results=@()
foreach($case in $cases){
 if([IO.Path]::GetFileName($case.file) -ne $case.file){throw 'El manifiesto contiene una ruta fuera del directorio de casos.'}
 $path=Join-Path $directory $case.file
 $form=[Activator]::CreateInstance($type)
 try {
  $type.GetMethod('get_txtpath',$flags).Invoke($form,@()).Text=$path
  $type.GetField('strPath',$flags).SetValue($form,$path)
  $type.GetField('intFormato',$flags).SetValue($form,607)
  $type.GetField('intPeriodo',$flags).SetValue($form,[int]$case.period)
  $detail=[Activator]::CreateInstance($assembly.GetType('DGII.PreValidado.DetailEnvios+Detalle607'))
  $arguments=[object[]]@([string]$case.issuer,[string]$case.period,$true,$detail)
  $type.GetMethod('Valida_607_DELIMITED',$flags).Invoke($form,$arguments) | Out-Null
  $errors=[int]$type.GetField('CantidadErrores',$flags).GetValue($form)
  $messages=(@($type.GetField('_Msg',$flags).GetValue($form).ToString(),$type.GetMethod('get_txtError',$flags).Invoke($form,@()).Text,$type.GetField('strRespuesta',$flags).GetValue($form),$type.GetField('strErrorCatch',$flags).GetValue($form)) | Where-Object {$_ -and $_ -ne '0'}) -join [Environment]::NewLine
  $passed=($errors -eq 0) -eq [bool]$case.expectedValid
  $results+= [pscustomobject]@{case=$case.name;file=$case.file;fileSha256=(Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant();expectedValid=[bool]$case.expectedValid;officialErrors=$errors;passed=$passed;messages=$messages}
 } finally { $form.Dispose() }
}
$result=[pscustomobject]@{officialSource='https://dgii.gov.do/herramientas/formularios/pre-validacion/Documents/Pre_Validado.zip';assemblyVersion=$assembly.GetName().Version.ToString();officialExeSha256=(Get-FileHash -LiteralPath $OfficialExe -Algorithm SHA256).Hash.ToLowerInvariant();checkedAtUtc=[DateTime]::UtcNow.ToString('o');execution='Unmodified official DGII parser invoked locally; form never shown; no filing or data transmission';results=$results}
$result | ConvertTo-Json -Depth 8 | Set-Content -Encoding UTF8 -LiteralPath $Report
$results | Format-Table case,officialErrors,passed -AutoSize
if($results.Where({-not $_.passed}).Count -gt 0){exit 1}
