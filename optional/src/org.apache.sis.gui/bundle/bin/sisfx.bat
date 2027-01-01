@echo off

REM Licensed to the Apache Software Foundation (ASF) under one or more
REM contributor license agreements.  See the NOTICE file distributed with
REM this work for additional information regarding copyright ownership.
REM The ASF licenses this file to you under the Apache License, Version 2.0
REM (the "License"); you may not use this file except in compliance with the
REM License.  You may obtain a copy of the License at
REM
REM    http://www.apache.org/licenses/LICENSE-2.0
REM
REM Unless required by applicable law or agreed to in writing, software
REM distributed under the License is distributed on an "AS IS" BASIS,
REM WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
REM See the License for the specific language governing permissions and
REM limitations under the License.


SETLOCAL
SET BASE_DIR=%~dp0\..
CALL "%BASE_DIR%\conf\setenv.bat"
IF NOT DEFINED SIS_DATA SET "SIS_DATA=%BASE_DIR%\data"
SET SIS_HOME=

REM Check for the presence of JavaFX using a sentinel JAR file.
REM The JavaFX version number is verified by the application at startup time.
REM If JavaFX has not been found, start the installation wizard.
IF DEFINED PATH_TO_FX IF NOT EXIST "%PATH_TO_FX%\javafx.controls.jar" SET PATH_TO_FX=
IF NOT DEFINED PATH_TO_FX (
    java --class-path "%BASE_DIR%\lib\app\org.apache.sis.gui.jar" org.apache.sis.gui.setup.FXFinder "%BASE_DIR%\conf\setenv.bat" || EXIT /B
    CALL "%BASE_DIR%\conf\setenv.bat" || EXIT /B
)

REM Prepare module path, then add optional dependencies if present.
REM Because of unnamed modules, need to update both module path and module set.
SET "MODULE_PATH=%PATH_TO_FX%;%BASE_DIR%\lib;%BASE_DIR%\lib\app\org.apache.sis.gui.jar"
SET ADD_OPTIONAL_MODULES=
IF EXIST "%BASE_DIR%\lib\UCAR\cdm-core-*.jar" SET "ADD_OPTIONAL_MODULES=--add-modules cdm.core,udunits,com.google.common"
IF EXIST "%BASE_DIR%\lib\UCAR\cdm-core-*.jar" SET "MODULE_PATH=%MODULE_PATH%;%BASE_DIR%\lib\UCAR"
IF EXIST "%BASE_DIR%\lib\AWS\s3-*.jar" SET "MODULE_PATH=%MODULE_PATH%;%BASE_DIR%\lib\AWS"

REM Execute SIS with any optional JAR that the user may put in the 'lib' directory.
java -splash:"%BASE_DIR%\lib\logo.png"^
     --module-path "%MODULE_PATH%"^
     --enable-native-access javafx.graphics,org.apache.sis.storage.gdal^
     -Djava.util.logging.config.class=org.apache.sis.util.logging.Initializer^
     -Djava.util.logging.config.file="%BASE_DIR%\conf\logging.properties"^
     -Dorg.apache.sis.trustedEnvironment=true^
     %ADD_OPTIONAL_MODULES%^
     --module org.apache.sis.gui/org.apache.sis.gui.DataViewer^
     %SIS_OPTS% %*
