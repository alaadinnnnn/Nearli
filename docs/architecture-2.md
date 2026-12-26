# Nearli 2.0 architecture and delivery plan

## Existing application

The app is a native Java Android application. It supports Android 8 and later, compiles against SDK 35 and targets SDK 35. The project uses the Android Gradle plugin 9.1.1 and Java 17. The app declares no third party Android libraries.

MainActivity creates the map, nearby list, settings, owner workspace and business detail dialog. ThemePalette supplies light and dark colors and 16 accents. Glyph draws the interface icons. Words and Android resources provide English and Arabic text. Place holds business details and status.

NearliMap implements Web Mercator projection, touch gestures, camera movement, location indicators and business markers. VectorMapData loads OpenFreeMap TileJSON and caches viewed vector tiles. VectorTile decodes OpenMapTiles geometry and draws map labels at screen resolution. Android LocationManager provides foreground fixes and tracking. PlacesSource queries OpenStreetMap through the configured Overpass endpoint. ReminderReceiver handles owner status reminders.

The included Node.js backend is available as source with a Dockerfile. The Android shared service address is currently empty. The app therefore uses its local owner workspace until a shared service is configured. Shared data availability depends on a running service and persistent storage.

## Current experience and gaps

The map opens first, with a floating search control, category strip, location and zoom controls, and attribution. Nearby displays a searchable list. Settings contains appearance, language, location, reminders and map preferences. Selecting a marker shows a preview that opens a draggable detail sheet.

The current place query uses a fixed radius of 2 km around the center, so it can miss visible places or include places outside the screen. Search filters the currently loaded list. Categories cover markets, pharmacies, food, florists and services. Individual markers can overlap. Directions currently open an external maps application. The map supports standard vector data only. It needs internet for uncached areas, and metadata loading can prevent offline startup. The custom renderer draws geometry on the UI thread, so performance on dense tiles needs device measurement.

OpenStreetMap place status is unconfirmed. Opening hours can be shown as source text. The owner workspace supports local shop details and reminders. Shared operation and additional business management features need a configured backend and further work.

## Design system

Use the map as the main surface. Keep search and essential controls near the edges, with visible map attribution. Use system sans serif for controls and body text, with a restrained serif display style for section headings. Keep text readable in Arabic and English and respect system font scaling.

Use the existing palette tokens for background, surface, text, muted text, border and accent. Keep status colors reserved for status. Use 8, 12, 16 and 24 dp spacing, 12 to 16 dp control corners and 24 dp sheet corners. Use a small shadow for floating controls. Use consistent line icons with accessible descriptions and at least 48 dp touch targets.

Sheets open from the bottom, scroll when content is long and can be dismissed by a visible close control or a downward drag. Short transitions respect the system animation setting and the app's reduced motion preference. Layouts use available width and cap large sheets at 560 dp.

## Routing choice

Valhalla supports driving and pedestrian costing in one routing service and returns route geometry, distance and estimated duration. Its service can be hosted with regional OpenStreetMap data. Nearli can use a configured Valhalla route endpoint and offer external directions when it is unavailable. Actual coverage and estimates depend on the deployed Syria data.

OSRM is a fast option with profiles prepared when the graph is built. Walking and driving require appropriately prepared datasets. GraphHopper offers routing profiles through its hosted Directions API and also has a self hosted engine. Hosted plans and coverage need evaluation before deployment. Public demo servers are unsuitable as a production dependency.

References

- [Valhalla routing API](https://valhalla.github.io/valhalla/api/route/api-reference/)
- [OSRM HTTP API](https://project-osrm.org/docs/v26.5.0/http)
- [OSRM profiles](https://project-osrm.org/docs/v6.0.0/api/profiles.html)
- [GraphHopper routing profiles](https://docs.graphhopper.com/guides/map-data-and-routing-profiles)
- [OpenFreeMap usage](https://openfreemap.org/quick_start/)

## Implementation roadmap

1. Improve map discovery with visible area queries, more categories, screen based marker clusters and explicit search submission. Retain the existing map renderer and location lifecycle.
2. Add route display for a configured Valhalla service, with walking and driving actions, distance, duration and clear error states. Keep external directions available when routing is unconfigured. Preserve viewed tiles across offline restarts.
3. Refine search, sheets and responsive layouts using the design tokens. Validate Arabic layout, larger text, reduced motion and small screens on devices.
4. Evaluate a shared business data service with PostgreSQL and PostGIS. Plan business photos, contacts, opening hours, promotions and statistics. Account and ownership features require separate specialist implementation and review.
5. Measure map frames, memory and battery on representative devices. Verify GPS, search, offline recovery and service failures with real deployments. Complete release packaging after the service and device checks are satisfied.

Standard maps use the existing vector source. Satellite and terrain layers require an additional licensed source and rendering support. No satellite imagery is bundled.

## First map increment

The existing renderer and location tracking remain in place. Search now queries the visible geographic bounds, with separate handling for the date line. The category strip includes all places, restaurants, hospitals and clinics, ATMs and fuel stations. Search can be submitted by the keyboard or the Search button. Results match names and address fields.

Nearby markers group at the current zoom level. Tapping a group zooms in. At the highest zoom levels, a list lets the user select places that share a location. A short transition highlights the selected marker.

Viewed tiles and place results are saved in the Android cache. Previously viewed areas can open using saved map metadata. Cached place results are marked as saved when refresh fails. Android may remove cached files to reclaim space.

Walking and driving controls can display a route, distance and estimated time when a Valhalla service is configured. Without one, they offer to open directions in an external maps service. The app requests location if an internal route needs it.

## Configuration and limits

Set `valhalla_route_url` in `app/src/main/res/values/map_services.xml` to the full route endpoint of a Valhalla deployment, such as the deployment's `/route` URL. The default is empty. The service must have routing data for the area. Route estimates depend on that data.

Set `place_data_endpoint` to a suitable Overpass service for deployment. The existing public endpoint discourages use by applications that only consume OSM data. The public Valhalla demo also has fair use conditions. See the [Overpass service information](https://wiki.openstreetmap.org/wiki/Overpass_API) and [Valhalla documentation](https://valhalla.github.io/valhalla/).

Queries are limited to 250 elements. Zoom in or search by category or name to narrow a busy area. Map layers for satellite and terrain, a shared business service, photo management, promotions and statistics remain future work.

## Verification

The Android development APK compiled and was packaged. Host checks passed for viewport containment, date line query splitting and Valhalla shape decoding. The configured Overpass hostname did not resolve in this environment, so live search remains unverified. Device checks for GPS, gestures, frame rate, battery use and screen layouts remain outstanding. Internal routing also needs a running service for an end to end check.

The current package uses the existing development signing setup. A release APK and Android App Bundle are pending the remaining modules and device and service checks.
