# Design notes

## Location

Android distinguishes approximate and precise location permission. Nearli accepts either, requests a current fix and shows the accuracy circle. It uses a recent fix when available and stops recentering after the user touches the map. Foreground updates move the location dot.

Sources

- [Android location permissions](https://developer.android.com/develop/sensors-and-location/location/permissions)
- [Android LocationManager](https://developer.android.com/reference/android/location/LocationManager)
- [Google Maps location indicator](https://support.google.com/maps/answer/2839911)

## Map movement

The map uses fractional zoom, pinch anchoring, drag velocity and a fling. Camera movement can be interrupted. Cached parent tiles remain visible while the requested tiles load. Tile decoding and downloads run outside the UI thread, and map drawing follows animation frames. Reduced motion disables animated camera moves and flings.

Sources

- [Android OverScroller](https://developer.android.com/reference/android/widget/OverScroller)
- [Android animation guidance](https://developer.android.com/develop/ui/views/animations/overview)
- [Android spring animation guidance](https://developer.android.com/develop/ui/views/animations/spring-animation)
- [MapLibre camera behavior](https://maplibre.org/maplibre-compose/camera/)
- [MapLibre gesture behavior](https://maplibre.org/maplibre-compose/interaction/)
- [Android rendering performance](https://developer.android.com/topic/performance/vitals/render)

## Nearby places

The map offers category filters and a place sheet with directions, opening hours and source information. OpenStreetMap entries have unconfirmed live status. Owner confirmations expire after three hours. Search is explicit after the user moves the map.

Sources

- [Google Maps nearby search](https://support.google.com/maps/answer/4610185)
- [OpenStreetMap opening hours syntax](https://wiki.openstreetmap.org/wiki/Key:opening_hours/specification)
- [OpenStreetMap tile usage policy](https://operations.osmfoundation.org/policies/tiles/)
- [Overpass public service usage guidance](https://wiki.openstreetmap.org/wiki/Overpass_API)
