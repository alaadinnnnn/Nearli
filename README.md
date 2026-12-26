# Nearli for Syria

The 2.0 map increment and delivery roadmap are described in [the architecture report](docs/architecture-2.md).

Native Android app for finding nearby shops. Open Settings to choose system, light or dark appearance. Tap the UI color row to expand or collapse the 16 interface colors.

## Owner workspace

Owners can create a profile and enter shop details immediately. When no shared service is configured, the profile and shop are saved on that device. The app makes this limitation visible during setup. The shop status reminder can be enabled or disabled in Settings.

For shared accounts and listings, host the included Node.js backend and set `nearli_server_url` in `app/src/main/res/values/map_services.xml` to its HTTPS address before building. The backend includes a Dockerfile and supports `PORT`, `HOST` and `NEARLI_DATA_FILE` for hosting with persistent storage. Existing local shop details can be loaded into the form when an owner creates a shared account without a shop.

## Map

The map loads OpenFreeMap vector tiles based on OpenStreetMap data. Roads, land and buildings are drawn from vector geometry, and labels are drawn at the screen resolution. Light and dark map styles are supported. The map caches viewed tiles and supports pinch zoom and momentum. Internet access is required for uncached areas. OpenStreetMap place search uses the configured Overpass service.

The map supports visible area search, marker groups and saved place results. To draw walking and driving routes in the app, set `valhalla_route_url` in `map_services.xml` to your Valhalla route endpoint. With the default empty value, the app offers external directions.

Nearli can find real OpenStreetMap places without owner entries. After the user allows nearby search, the map refreshes the visible area when moved. Shops and shopping malls are available in the category strip. Search also accepts category names, and Find an area can move the map to a city or neighborhood when the device geocoder is available.

The Google Maps buttons open live searches or navigation in Google Maps, with a browser fallback. Google business data is displayed by Google Maps. The map and place records inside Nearli continue to use OpenStreetMap. Embedding Google maps and place data would require a configured Google Maps Platform project and its applicable billing and terms.

Set the vector TileJSON address, attribution and place service address in `map_services.xml` for your deployment. The vector data must follow the OpenMapTiles schema. Public map and Overpass services have usage policies and availability limits. Arrange services suitable for your customer traffic before publishing.

## Android Studio

Open this folder in Android Studio and sync Gradle. The project supports Android 8.0 and later and uses Android SDK Platform 35.
