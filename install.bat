@echo off
rem Installs OneTap on the head unit. Run it next to OneTap-v3.1.apk with the head unit connected over adb.
cd /d "%~dp0"
adb install -r -g OneTap-v3.1.apk || goto fail
adb shell pm grant com.haval.modebar android.permission.WRITE_SECURE_SETTINGS || goto fail
adb shell am start -n com.haval.modebar/.MainActivity || goto fail
echo.
echo Done.
pause
exit /b 0
:fail
echo.
echo FAILED, see the message above.
pause
exit /b 1
