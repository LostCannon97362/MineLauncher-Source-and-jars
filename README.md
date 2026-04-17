# MineLauncher

Simple Java-based Minecraft launcher setup UI.

## Features

- Step 2 installer screen
- Requires choosing Java, Bedrock, or both
- Continue button stays disabled until at least one edition is selected

## Build and run

From the project root:

```bash
gradle run
```

Or build a jar:

```bash
gradle clean build
```

## Microsoft sign-in

This launcher uses the Microsoft OAuth device code flow to require a sign-in before continuing. You must register an application in the Azure app portal, then replace `YOUR_CLIENT_ID` in `src/main/java/com/minelauncher/MineLauncher.java` with your app's client ID.

## License key generator

A second bundled app is available at `src/main/java/com/minelauncher/KeyGenerator.java`. It generates license or beta keys and stores them in `license-keys.csv`.

The launcher validates keys against `license-keys.csv` and redeems them on successful validation, so each key works only once.

## Notes

This is a UI prototype and does not perform actual Minecraft installation or launch. It demonstrates the required Microsoft sign-in flow plus edition selection.
