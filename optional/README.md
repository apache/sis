# Optional modules of Apache SIS

The `src` sub-directory contains modules included in Apache SIS releases,
but which are buildable or executable only if some dependencies are added
by the users themselves. Those dependencies are not distributed with Apache
SIS releases because they are under more restrictive licenses than Apache 2.
If those dependencies are not provided, Apache SIS [endorsed](../endorsed)
modules will still work but without Graphical User Interface (GUI).

GDAL is temporarily provided as an optional module despite its permissive license
because it requires Java 22, while the main Apache SIS modules target Java 11.
The same applies to ANARI, which also depends on the `org.apache.sis.geometry`
module of the [incubator](../incubator).

## Configuration

Paths to dependencies are specified by the following environment variables.
After those variables are set, `gradle assemble` can be executed as usual.

### JavaFX

JavaFX is licensed under GPL with classpath exception. The JavaFX SDK can be
downloaded from the [OpenJFX web site](https://openjfx.io/) and installed in
any directory. The path to the directory containing the JAR files is specified
in Unix shell as below (change the `/usr/lib/jvm/openjfx` path as needed):

    export PATH_TO_FX=/usr/lib/jvm/openjfx

### ANARI

The `org.apache.sis.anari` module needs the [ANARI](https://www.khronos.org/anari/)
library and at least one device library at execution time, but not for building.
The library path is given by a system property (default is `~/.local/lib64/libanari.so`):

    java -Danari.library=/usr/lib64/libanari.so ...

Applications can also download prebuilt libraries with the `org.apache.sis.anari.bundle` package.
The folder where they are installed and the list of releases have defaults which can be changed
in the Java API or by system properties:

    java -Danari.bundle.folder=/opt/anari -Danari.bundle.releases=https://example.org/anari/releases.log ...

The `org.apache.sis.anari.javafx` module additionally needs JavaFX, as described above.


## Running the JavaFX application

A ZIP file containing a subset of Apache SIS modules and dependencies is built
in the `build/bundle/` sub-directory. That ZIP file can be unzipped in any directory.
The application is launched by running the `./bin/sisfx` script.
