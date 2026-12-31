/*
 * Copyright 2013 Google Inc.
 * Copyright 2026 The CandyOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.android.apps.dashclock.weather;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.text.TextUtils;

import com.google.android.apps.dashclock.Utils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.nurik.roman.dashclock.R;

import static com.google.android.apps.dashclock.LogUtils.LOGD;
import static com.google.android.apps.dashclock.LogUtils.LOGW;
import static com.google.android.apps.dashclock.LogUtils.makeLogTag;

/**
 * CandyOS: Yahoo's weather and GeoPlanet APIs shut down years ago. This keeps the class
 * name and the interface the rest of DashClock uses, but talks to Open-Meteo
 * (open-meteo.com: free, no API key, open source): its forecast API for the weather and
 * its geocoding API for the location search. A "WOEID" is now "latitude:longitude", so
 * saved manual locations ("woeid,display name") keep their format. Open-Meteo's WMO
 * weather codes are mapped to the Yahoo condition codes WeatherData's icons use.
 */
class YahooWeatherApiClient {
    private static final String TAG = makeLogTag(YahooWeatherApiClient.class);

    private static final int MAX_SEARCH_RESULTS = 10;

    private static String sWeatherUnits = "f";
    private static Context sContext;

    /** For the reverse geocoder (town names); WeatherExtension sets it. */
    static void setContext(Context context) {
        sContext = context.getApplicationContext();
    }

    public static void setWeatherUnits(String weatherUnits) {
        sWeatherUnits = weatherUnits;
    }

    public static WeatherData getWeatherForLocationInfo(LocationInfo locationInfo)
            throws CantGetWeatherException {
        for (String woeid : locationInfo.woeids) {
            LOGD(TAG, "Trying location: " + woeid);
            WeatherData data = getWeatherForWoeid(woeid, locationInfo.town);
            if (data != null
                    && data.conditionCode != WeatherData.INVALID_CONDITION
                    && data.temperature != WeatherData.INVALID_TEMPERATURE) {
                return data;
            }
        }
        throw new CantGetWeatherException(true, R.string.no_weather_data);
    }

    public static WeatherData getWeatherForWoeid(String woeid, String town)
            throws CantGetWeatherException {
        double[] latLon = parseLatLon(woeid);
        if (latLon == null) {
            // a Yahoo WOEID saved by an older DashClock: can't be used any more
            throw new CantGetWeatherException(true, R.string.no_weather_data,
                    "Not a latitude:longitude location: " + woeid);
        }
        String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                        + "&current=temperature_2m,weather_code,is_day"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min"
                        + "&forecast_days=1&timezone=auto&temperature_unit=%s",
                latLon[0], latLon[1], "c".equals(sWeatherUnits) ? "celsius" : "fahrenheit");
        try {
            JSONObject json = new JSONObject(get(url));
            JSONObject current = json.getJSONObject("current");
            boolean day = current.optInt("is_day", 1) == 1;
            WeatherData data = new WeatherData();
            data.temperature = (int) Math.round(current.getDouble("temperature_2m"));
            int code = current.getInt("weather_code");
            data.conditionCode = toYahooCode(code, day);
            data.conditionText = describe(code);

            JSONObject daily = json.optJSONObject("daily");
            if (daily != null) {
                int dailyCode = daily.getJSONArray("weather_code").getInt(0);
                data.todayForecastConditionCode = toYahooCode(dailyCode, true);
                data.forecastText = describe(dailyCode);
                data.high = (int) Math.round(
                        daily.getJSONArray("temperature_2m_max").getDouble(0));
                data.low = (int) Math.round(
                        daily.getJSONArray("temperature_2m_min").getDouble(0));
            }
            data.location = town;
            return data;
        } catch (IOException | JSONException e) {
            throw new CantGetWeatherException(true, R.string.no_weather_data,
                    "Error reading the Open-Meteo forecast.", e);
        }
    }

    /** The device's location, plus its town name if the phone can look it up. */
    public static LocationInfo getLocationInfo(Location location) throws CantGetWeatherException {
        LocationInfo li = new LocationInfo();
        li.woeids.add(String.format(Locale.US, "%.4f:%.4f",
                location.getLatitude(), location.getLongitude()));
        li.town = reverseGeocode(location.getLatitude(), location.getLongitude());
        return li;
    }

    public static List<LocationSearchResult> findLocationsAutocomplete(String startsWith) {
        List<LocationSearchResult> results = new ArrayList<LocationSearchResult>();
        if (TextUtils.isEmpty(startsWith) || startsWith.trim().length() < 2) {
            return results;
        }
        try {
            String url = "https://geocoding-api.open-meteo.com/v1/search?name="
                    + URLEncoder.encode(startsWith.trim(), "UTF-8")
                    + "&count=" + MAX_SEARCH_RESULTS
                    + "&language=" + Locale.getDefault().getLanguage()
                    + "&format=json";
            JSONArray found = new JSONObject(get(url)).optJSONArray("results");
            if (found == null) return results;
            for (int i = 0; i < found.length(); i++) {
                JSONObject place = found.getJSONObject(i);
                LocationSearchResult r = new LocationSearchResult();
                r.woeid = String.format(Locale.US, "%.4f:%.4f",
                        place.getDouble("latitude"), place.getDouble("longitude"));
                String admin = place.optString("admin1", "");
                r.displayName = TextUtils.isEmpty(admin)
                        ? place.getString("name")
                        : place.getString("name") + ", " + admin;
                r.country = place.optString("country", "");
                results.add(r);
            }
        } catch (IOException | JSONException e) {
            LOGW(TAG, "Location search failed: " + e);
        }
        return results;
    }

    private static String reverseGeocode(double lat, double lon) {
        if (sContext == null || !Geocoder.isPresent()) return null;
        try {
            List<Address> addresses = new Geocoder(sContext, Locale.getDefault())
                    .getFromLocation(lat, lon, 1);
            if (addresses == null || addresses.isEmpty()) return null;
            Address a = addresses.get(0);
            String town = a.getLocality() != null ? a.getLocality() : a.getSubAdminArea();
            if (town == null) return a.getAdminArea();
            return a.getAdminArea() != null ? town + ", " + a.getAdminArea() : town;
        } catch (IOException | RuntimeException e) {
            LOGW(TAG, "No town name for the location: " + e);
            return null;
        }
    }

    private static double[] parseLatLon(String woeid) {
        if (woeid == null) return null;
        String[] parts = woeid.split(":");
        if (parts.length != 2) return null;
        try {
            return new double[] {Double.parseDouble(parts[0]), Double.parseDouble(parts[1])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String get(String url) throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = Utils.openUrlConnection(url);
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + status + " from " + url);
            }
            InputStream in = connection.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    /** WMO weather code (Open-Meteo) to the Yahoo condition code DashClock's icons use. */
    static int toYahooCode(int wmo, boolean day) {
        switch (wmo) {
            case 0: return day ? 32 : 31;      // sunny / clear night
            case 1: return day ? 34 : 33;      // fair
            case 2: return day ? 30 : 29;      // partly cloudy
            case 3: return 26;                 // cloudy
            case 45: case 48: return 20;       // fog
            case 51: case 53: case 55: return 9;   // drizzle
            case 56: case 57: return 8;        // freezing drizzle
            case 61: case 63: case 65: return 12;  // rain
            case 66: case 67: return 10;       // freezing rain
            case 71: case 73: case 75: return 16;  // snow
            case 77: return 13;                // snow grains
            case 80: case 81: case 82: return 11;  // showers
            case 85: case 86: return 46;       // snow showers
            case 95: return 4;                 // thunderstorm
            case 96: case 99: return 17;       // thunderstorm with hail
            default: return WeatherData.INVALID_CONDITION;
        }
    }

    static String describe(int wmo) {
        switch (wmo) {
            case 0: return "Clear";
            case 1: return "Mostly clear";
            case 2: return "Partly cloudy";
            case 3: return "Cloudy";
            case 45: case 48: return "Fog";
            case 51: case 53: case 55: return "Drizzle";
            case 56: case 57: return "Freezing drizzle";
            case 61: return "Light rain";
            case 63: return "Rain";
            case 65: return "Heavy rain";
            case 66: case 67: return "Freezing rain";
            case 71: return "Light snow";
            case 73: return "Snow";
            case 75: return "Heavy snow";
            case 77: return "Snow grains";
            case 80: case 81: return "Showers";
            case 82: return "Heavy showers";
            case 85: case 86: return "Snow showers";
            case 95: return "Thunderstorms";
            case 96: case 99: return "Thunderstorms with hail";
            default: return "";
        }
    }

    public static class LocationInfo {
        // Sorted by decreasing precision; CandyOS: "latitude:longitude" strings
        List<String> woeids = new ArrayList<String>();
        String town;
    }

    public static class LocationSearchResult {
        String woeid;
        String displayName;
        String country;
    }
}
