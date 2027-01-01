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
SET "SIS_HOME=%BASE_DIR%"
IF NOT DEFINED SIS_DATA SET "SIS_DATA=%BASE_DIR%\data"

REM Prepare module path, then add optional dependencies if present.
REM Because of unnamed modules, need to update both module path and module set.
SET "MODULE_PATH=%BASE_DIR%\lib;%BASE_DIR%\lib\app\org.apache.sis.console.jar"
SET "ADD_OPTIONAL_MODULES=--add-modules org.apache.sis.console"
IF EXIST "%BASE_DIR%\lib\UCAR\cdm-core-*.jar" SET "ADD_OPTIONAL_MODULES=%ADD_OPTIONAL_MODULES%,cdm.core,udunits,com.google.common"
IF EXIST "%BASE_DIR%\lib\UCAR\cdm-core-*.jar" SET "MODULE_PATH=%MODULE_PATH%;%BASE_DIR%\lib\UCAR"
IF EXIST "%BASE_DIR%\lib\AWS\s3-*.jar" SET "MODULE_PATH=%MODULE_PATH%;%BASE_DIR%\lib\AWS"

REM Execute JShell with SIS modules. Options prefixed by -R apply to the JVM executing the code snippets.
jshell --module-path "%MODULE_PATH%" %ADD_OPTIONAL_MODULES%^
       -R--enable-native-access=org.apache.sis.storage.gdal^
       -R-Djava.util.logging.config.class=org.apache.sis.util.logging.Initializer^
       -R-Djava.util.logging.config.file="%BASE_DIR%\conf\logging.properties"^
       -R-Dorg.apache.sis.trustedEnvironment=true^
       --startup "%BASE_DIR%\conf\imports.jsh"^
       %*
