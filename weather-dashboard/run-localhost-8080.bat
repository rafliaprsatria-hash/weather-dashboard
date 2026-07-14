@echo off
cd /d "%~dp0"
javac -d . src\WeatherServer.java src\WeatherDashboard.java
java -cp . src.WeatherServer
