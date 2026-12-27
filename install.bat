@echo off
rem Installs DrvMode F7 on the head unit. Run it next to DrvMode-F7-2.19.apk with the head unit connected over adb.
cd /d "%~dp0"
adb install -r -g DrvMode-F7-2.19.apk || goto fail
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
