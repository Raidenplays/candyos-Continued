/*
 * Copyright (C) 2026 CandyOS
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.cyanogenmod.lockclock.weather;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.net.Uri;
import android.util.Log;

import com.cyanogenmod.lockclock.R;
import com.cyanogenmod.lockclock.weather.WeatherInfo.DayForecast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * CandyOS: weather from Open-Meteo (open-meteo.com), in place of CM11's Yahoo! Weather (its API
 * was shut down in 2019) and OpenWeatherMap (the key CM shipped no longer works). Open-Meteo is
 * free, needs no key and has no account.
 *
 * <p>Privacy: only coordinates rounded to two decimals (about a kilometre) are sent, or the
 * place name typed into the custom location search. A custom location's id is "lat,lon".
 *
 * <p>Open-Meteo reports WMO weather codes; they are mapped onto the Yahoo condition codes
 * (0-47) that cLock's icon sets and condition strings are keyed on.
 */
public class OpenMeteoProvider implements WeatherProvider {
    private static final String TAG = "OpenMeteoProvider";

    private static final int FORECAST_DAYS = 5;

    private static final String URL_FORECAST = "https://api.open-meteo.com/v1/forecast"
            + "?latitude=%.2f&longitude=%.2f"
            + "&current=temperature_2m,relative_humidity_2m,weather_code,is_day,"
            + "wind_speed_10m,wind_direction_10m"
            + "&daily=weather_code,temperature_2m_max,temperature_2m_min"
            + "&timezone=auto&forecast_days=" + FORECAST_DAYS
            + "&temperature_unit=%s&wind_speed_unit=%s";

    private static final String URL_SEARCH = "https://geocoding-api.open-meteo.com/v1/search"
            + "?name=%s&count=10&language=%s&format=json";

    private final Context mContext;

    public OpenMeteoProvider(Context context) {
        mContext = context;
    }

    @Override
    public int getNameResourceId() {
        return R.string.weather_source_openmeteo;
    }

    @Override
    public List<LocationResult> getLocations(String input) {
        String url = String.format(Locale.US, URL_SEARCH, Uri.encode(input), getLanguageCode());
        String response = HttpRetriever.retrieve(url);
        if (response == null) {
            return null;
        }
        try {
            JSONObject json = new JSONObject(response);
            ArrayList<LocationResult> results = new ArrayList<LocationResult>();
            JSONArray list = json.optJSONArray("results");
            if (list == null) {
                return results; // nothing found
            }
            for (int i = 0; i < list.length(); i++) {
                JSONObject r = list.getJSONObject(i);
                LocationResult location = new LocationResult();
                location.id = String.format(Locale.US, "%.4f,%.4f",
                        r.getDouble("latitude"), r.getDouble("longitude"));
                location.city = r.getString("name");
                String admin = r.optString("admin1", null);
                if (admin != null && !admin.isEmpty() && !admin.equals(location.city)) {
                    location.city = location.city + ", " + admin;
                }
                location.countryId = r.optString("country_code", null);
                location.country = r.optString("country", null);
                JSONArray postcodes = r.optJSONArray("postcodes");
                if (postcodes != null && postcodes.length() > 0) {
                    location.postal = postcodes.getString(0);
                }
                results.add(location);
            }
            return results;
        } catch (JSONException e) {
            Log.w(TAG, "Received malformed location data (input=" + input + ")", e);
        }
        return null;
    }

    @Override
    public WeatherInfo getWeatherInfo(String id, String localizedCityName, boolean metric) {
        String[] parts = id != null ? id.split(",") : new String[0];
        if (parts.length != 2) {
            Log.w(TAG, "Not an Open-Meteo location id: " + id);
            return null;
        }
        try {
            return handleWeatherRequest(Double.parseDouble(parts[0]),
                    Double.parseDouble(parts[1]), localizedCityName, metric);
        } catch (NumberFormatException e) {
            Log.w(TAG, "Not an Open-Meteo location id: " + id);
            return null;
        }
    }

    @Override
    public WeatherInfo getWeatherInfo(Location location, boolean metric) {
        return handleWeatherRequest(location.getLatitude(), location.getLongitude(),
                cityName(location), metric);
    }

    private WeatherInfo handleWeatherRequest(double lat, double lon, String city,
            boolean metric) {
        String url = String.format(Locale.US, URL_FORECAST, lat, lon,
                metric ? "celsius" : "fahrenheit", metric ? "kmh" : "mph");
        String response = HttpRetriever.retrieve(url);
        if (response == null) {
            return null;
        }
        try {
            JSONObject json = new JSONObject(response);
            JSONObject current = json.getJSONObject("current");
            boolean day = current.optInt("is_day", 1) == 1;
            int code = mapWmoCode(current.getInt("weather_code"), day);

            JSONObject daily = json.getJSONObject("daily");
            JSONArray codes = daily.getJSONArray("weather_code");
            JSONArray highs = daily.getJSONArray("temperature_2m_max");
            JSONArray lows = daily.getJSONArray("temperature_2m_min");
            ArrayList<DayForecast> forecasts = new ArrayList<DayForecast>();
            for (int i = 0; i < codes.length(); i++) {
                int dayCode = mapWmoCode(codes.getInt(i), true);
                forecasts.add(new DayForecast(
                        /* low */ (float) lows.optDouble(i, Double.NaN),
                        /* high */ (float) highs.optDouble(i, Double.NaN),
                        /* condition */ conditionName(dayCode),
                        /* conditionCode */ dayCode));
            }
            if (forecasts.isEmpty()) {
                throw new JSONException("Empty forecast");
            }

            WeatherInfo w = new WeatherInfo(mContext,
                    String.format(Locale.US, "%.4f,%.4f", lat, lon),
                    city != null ? city : "",
                    /* condition */ conditionName(code),
                    /* conditionCode */ code,
                    /* temperature */ (float) current.getDouble("temperature_2m"),
                    /* tempUnit */ metric ? "C" : "F",
                    /* humidity */ (float) current.optDouble("relative_humidity_2m", Double.NaN),
                    /* wind */ (float) current.optDouble("wind_speed_10m", Double.NaN),
                    /* windDir */ current.optInt("wind_direction_10m", 0),
                    /* speedUnit */ mContext.getString(metric
                            ? R.string.weather_kph : R.string.weather_mph),
                    forecasts,
                    System.currentTimeMillis());
            Log.d(TAG, "Weather updated: " + w);
            return w;
        } catch (JSONException e) {
            Log.w(TAG, "Received malformed weather data", e);
        }
        return null;
    }

    /** The town for the widget's city line, from the system geocoder if there is one. */
    private String cityName(Location location) {
        if (!Geocoder.isPresent()) {
            return null;
        }
        try {
            List<Address> found = new Geocoder(mContext, Locale.getDefault())
                    .getFromLocation(location.getLatitude(), location.getLongitude(), 1);
            if (found != null && !found.isEmpty()) {
                Address a = found.get(0);
                if (a.getLocality() != null) return a.getLocality();
                if (a.getSubAdminArea() != null) return a.getSubAdminArea();
                return a.getAdminArea();
            }
        } catch (Exception e) {
            Log.w(TAG, "Geocoder failed", e);
        }
        return null;
    }

    /**
     * The stored condition text. WeatherInfo shows the translated weather_<code> string for
     * every code cLock knows, so this is only shown for an unknown one: nothing.
     */
    private static String conditionName(int code) {
        return "";
    }

    /**
     * WMO weather interpretation codes (Open-Meteo's weather_code) onto the Yahoo condition
     * codes cLock's icons and strings use.
     */
    static int mapWmoCode(int wmo, boolean day) {
        switch (wmo) {
            case 0: return day ? 32 : 31;            // clear: sunny / clear night
            case 1: return day ? 34 : 33;            // mainly clear: fair
            case 2: return day ? 30 : 29;            // partly cloudy
            case 3: return 26;                       // overcast: cloudy
            case 45: case 48: return 20;             // fog, rime fog
            case 51: case 53: case 55: return 9;     // drizzle
            case 56: case 57: return 8;              // freezing drizzle
            case 61: return 11;                      // slight rain: showers
            case 63: case 65: return 12;             // rain, heavy rain
            case 66: case 67: return 10;             // freezing rain
            case 71: return 14;                      // slight snow: light snow showers
            case 73: return 16;                      // snow
            case 75: return 41;                      // heavy snow
            case 77: return 13;                      // snow grains: flurries
            case 80: case 81: return 11;             // rain showers
            case 82: return 12;                      // violent rain showers
            case 85: return 14;                      // snow showers
            case 86: return 41;                      // heavy snow showers
            case 95: return 4;                       // thunderstorm
            case 96: return 38;                      // thunderstorm, slight hail
            case 99: return 3;                       // thunderstorm, heavy hail: severe
            default: return -1;
        }
    }

    private String getLanguageCode() {
        String lang = mContext.getResources().getConfiguration().getLocales().get(0).getLanguage();
        return lang.isEmpty() ? "en" : lang;
    }
}
