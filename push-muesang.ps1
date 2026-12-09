$log = 'C:\Users\tawonnn\muesang-push\push-log.txt'
try {
  Set-Location 'C:\Users\tawonnn\muesang-push'
  git config credential.helper manager
  "MULAI PUSH $(Get-Date -Format 'HH:mm:ss')" | Set-Content -Encoding UTF8 $log
  $out = git push -u origin main 2>&1 | Out-String
  "SELESAI PUSH $(Get-Date -Format 'HH:mm:ss')" | Add-Content -Encoding UTF8 $log
  $out | Add-Content -Encoding UTF8 $log
} catch {
  "GAGAL: $($_.Exception.Message)" | Add-Content -Encoding UTF8 $log
}
