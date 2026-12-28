# Nearli for Syria

## Features in 2.0 m15

- Save places on the device from the expanded place card and reopen them from Nearby.
- Filter for places with a recent owner-confirmed open status. Unconfirmed OpenStreetMap places are excluded.
- View owner confirmation age, weekly hours, and date-specific special hours. Schedule estimates use the shop time zone.
- Owners can upload a business photo. With a connected Nearli service, customers can write ratings and reviews and report incorrect information. Owners can resolve reports for their shops.
- Download one visible map area and its currently loaded places in Settings → Offline maps. The download is limited to 250 tiles and 30 MB. Offline browsing and search cover the saved area. Route calculation and live updates require a connection.
- Foreground navigation can speak maneuvers using the device's text-to-speech engine. Voice can be disabled in Settings.
- Traffic-aware driving routes can be enabled for a Valhalla deployment with a live traffic overlay. Set `valhalla_route_url` to that deployment and `valhalla_live_traffic` to true. The default public routing endpoint does not supply a guaranteed live feed.

Shared reviews, reports, photos and shop listings require a hosted Nearli backend. Configure its HTTPS base URL in `app/src/main/res/values/map_services.xml` before building. Set `NEARLI_DATA_FILE` to persistent storage and `NEARLI_SECURE_COOKIES=1` behind HTTPS. Set a random `NEARLI_ADMIN_TOKEN` of at least 32 characters to access `GET /api/admin/reports`, `GET /api/admin/reviews`, `POST /api/admin/resolve-report` and `POST /api/admin/remove-review` with a Bearer token. Back up the data file and use a single backend instance with this file-based storage.

Run backend integration tests with `node --test backend/server.test.js` from the project root. The public map and routing services have usage limits. Review the service terms and arrange production hosting and traffic coverage before launch.

## Owner update

Shop owners capture their location using precise Android location permission. The form shows a confirmation when GPS returns a location within 100 meters. Weekly hours use a switch for each day and time selection wheels. The owner workspace includes a switch to confirm the current status. Navigation uses icons with accessibility labels.

Shared owner accounts and shop listings require the included backend to be hosted with persistent storage. Set `nearli_server_url` to its HTTPS base address before building an APK for multiple phones. Without a configured server, owner profiles and shops remain on the device. Public map and routing services also need production hosting arrangements before a public launch.

The 2.0 map increment and delivery roadmap are described in [the architecture report](docs/architecture-2.md).

Native Android app for finding nearby shops. Daylight is the default light appearance with blue controls and a perspective map. Open Settings to choose system, light or dark appearance and expand the UI color row for 18 colors. The first launch of the Daylight update applies its defaults once. Later choices are retained.

The map uses OpenStreetMap vector data. The 3D control switches between a flat map and a tilted view. At street zoom levels, building footprints are drawn with walls and roofs using the supplied heights and minimum heights. When height is missing, the renderer uses building levels if available, otherwise a 5 meter estimate. Buildings marked to hide 3D remain flat.

## Owner workspace

Owners can create a profile and enter shop details immediately. When no shared service is configured, the profile and shop are saved on that device. The app makes this limitation visible during setup. The shop status reminder can be enabled or disabled in Settings.

For shared accounts and listings, host the included Node.js backend and set `nearli_server_url` in `app/src/main/res/values/map_services.xml` to its HTTPS address before building. The backend includes a Dockerfile and supports `PORT`, `HOST` and `NEARLI_DATA_FILE` for hosting with persistent storage. Existing local shop details can be loaded into the form when an owner creates a shared account without a shop.

## Map

The map loads OpenFreeMap vector tiles based on OpenStreetMap data. Roads, land and buildings are rendered into cached tiles on background workers, while labels are drawn at screen resolution. Light and dark map styles are supported. The map caches viewed tiles and supports pinch zoom and momentum. Internet access is required for uncached areas. OpenStreetMap place search uses the configured Overpass service. Building detail depends on the available map data and varies by area.

The Map, Nearby and Settings tabs remain visible during normal browsing. Nearby opens a floating panel over the map with the closest available result. Tap the search field or drag the handle to reveal categories and recent places. Select a place for its actions and status. Tap the hours or swipe up on the handle for weekly hours.

In-app icons come from [Lucide 0.468.0](https://lucide.dev/license). The license and copyright notices are included in `app/src/main/assets/licenses/lucide.txt`. The Android vector resources are derived from the corresponding Lucide SVGs, including mirrored and rotated U-turn icons.

The browsing interactions draw on the [Apple Maps user guide](https://support.apple.com/guide/iphone/iphbaf51b2c0/ios) and Apple's [map](https://developer.apple.com/design/human-interface-guidelines/maps), [sheet](https://developer.apple.com/design/human-interface-guidelines/sheets) and [motion](https://developer.apple.com/design/human-interface-guidelines/motion) guidance. Nearli uses native Android views and its existing map renderer.

The map supports visible area search, marker groups and saved place results.

## In-app directions preview

Tap a place, then Directions or Walk/Drive. Nearli requests a route after asking for consent, draws it on the map and shows the available steps. Start guidance follows foreground location updates and advances the displayed steps. If the user appears off route, they can request a new route. Guidance stops receiving location updates when the app is in the background. Voice prompts and traffic data are not included. Route requests use Arabic or English according to the selected language. The app indicates when the service falls back to English.

The preview defaults to the public FOSSGIS Valhalla demo endpoint. It has fair-use limits and no availability guarantee. Before publishing to customers, replace `valhalla_route_url` in `map_services.xml` with a suitable hosted or self-hosted HTTPS Valhalla `/route` endpoint. The service receives the current and destination coordinates only after the user allows directions for the session. The app identifies requests with `X-Client-Id: Nearli-Android`.

Nearli can find real OpenStreetMap places without owner entries. After the user allows nearby search, the map refreshes the visible area when moved. Shops and shopping malls are available in the category strip. Search also accepts category names, and Find an area can move the map to a city or neighborhood when the device geocoder is available.

The Google Maps buttons open live searches or navigation in Google Maps, with a browser fallback. Google business data is displayed by Google Maps. The map and place records inside Nearli continue to use OpenStreetMap. Embedding Google maps and place data would require a configured Google Maps Platform project and its applicable billing and terms.

Set the vector TileJSON address, attribution and place service address in `map_services.xml` for your deployment. The vector data must follow the OpenMapTiles schema. Public map and Overpass services have usage policies and availability limits. Arrange services suitable for your customer traffic before publishing.

## Android Studio

Open this folder in Android Studio and sync Gradle. The project supports Android 8.0 and later and uses Android SDK Platform 35.
