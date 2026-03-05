# Karoo Buienradar

Een extensie voor de Hammerhead Karoo 3 fietscomputer die regendata van Buienradar toont.

## Installeren

Download de nieuwste APK van de [releases pagina](https://github.com/lveld/karoo-buienradar/releases/latest) en installeer via ADB:

```bash
adb install buienradar.apk
```

Of verbind de Karoo via USB en gebruik het volledige pad:

```bash
~/Library/Android/sdk/platform-tools/adb install buienradar.apk
```

### Data fields toevoegen op de Karoo

1. Instellingen → Profiel bewerken
2. Kies een rijpagina → Data field toevoegen
3. Zoek op "Regen" of "Buienradar"

## Data fields

### Regenradar
Staafdiagram met de regenintensiteit voor de komende 2 uur op jouw GPS-locatie.

- 24 staven van elk 5 minuten = 2 uur vooruit
- Kleuren: lichtblauw (lichte regen) → blauw → rood (zware regen)
- Statustekst: "Geen regen (2u)" / "Droog ~20min" / "Regen nu!"
- Werkt via WiFi en via Bluetooth companion app

### Regenkaart
Actuele neerslagradar van Nederland als kaartje.

- Elke 5 minuten vernieuwd
- Werkt via WiFi en via Bluetooth companion app

## Zelf bouwen

### Vereisten
- Android Studio
- GitHub account met Personal Access Token (`read:packages` scope)

### Setup

1. Clone de repo:
   ```bash
   git clone https://github.com/lveld/karoo-buienradar.git
   cd karoo-buienradar
   ```

2. Maak een `local.properties` aan op basis van het template:
   ```bash
   cp local.properties.template local.properties
   ```

3. Vul in `local.properties` in:
   ```
   sdk.dir=/Users/JOUW_NAAM/Library/Android/sdk
   gpr.user=JOUW_GITHUB_GEBRUIKERSNAAM
   gpr.key=JOUW_GITHUB_TOKEN
   ```
   Token aanmaken via: https://github.com/settings/tokens (scope: `read:packages`)

4. Open het project in Android Studio en wacht op Gradle sync.

5. Bouw de APK: **Build → Generate App Bundles or APKs → Generate APKs**

## Data bronnen

- Regendata per locatie: [gps.buienradar.nl](https://gps.buienradar.nl/getrr.php)
- Radarkaart: [image.buienradar.nl](https://image.buienradar.nl)

Gebruik alleen toegestaan voor niet-commerciële doeleinden. Bronvermelding: [Buienradar.nl](https://www.buienradar.nl)

## Gebouwd met

- [karoo-ext SDK](https://github.com/hammerheadnav/karoo-ext) — Hammerhead Extensions SDK
