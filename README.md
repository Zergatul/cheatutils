# Cheat Utils

## Warning

The GitHub **Download ZIP** archive does not include the required Git submodules.

Clone the repository with its submodules instead:

```bat
git clone --recurse-submodules https://github.com/Zergatul/cheatutils.git
```

## Build

JDK 17 is required. Run the Gradle wrapper from the directory for the desired mod loader:

```sh
cd fabric
gradlew build
```

or:

```sh
cd forge
gradlew build
```

The resulting jar is written to that loader's `build/libs` directory.

## Debugging/Customizing Web App

In development, the mod reads shared files directly from `cheatutils-web/web` and branch-specific files from `common/resources/web`. Initialize the submodule in an existing checkout with `git submodule update --init cheatutils-web`. Refresh the browser after editing a file.

To customize the web app in a packaged mod, copy the contents of both directories into one directory, preserving their relative paths. You can also extract the `web` directory from the mod JAR. Point the following JVM argument in the Minecraft Launcher at the directory containing `index.html` and `modules.js`:

```
-Dcheatutils.web.dir=C:\full\path\to\web\directory
```

The local web interface will use static files from this directory instead of the files packaged in the mod jar.