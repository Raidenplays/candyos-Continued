/*
 * Copyright (C) 2013 The CyanogenMod Project
 * Copyright (C) 2026 The CandyOS Project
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

package com.android.dialer.settings;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceScreen;
import android.telecom.TelecomManager;
import android.text.TextUtils;
import android.view.MenuItem;

import com.android.contacts.common.compat.BlacklistUtils;
import com.android.contacts.common.compat.CMSettings;
import com.android.dialer.R;

import java.util.Locale;

/**
 * CandyOS: CyanogenMod 11's own call settings, from its Phone app's CallFeaturesSetting
 * (packages/services/Telephony). The handlers are CM11's, storing the same keys and values,
 * in {@link CMSettings} instead of Settings.System. The blacklist entry opens the system's
 * blocked-numbers list, which CandyOS's blacklist uses (see {@link BlacklistUtils}), in
 * place of CM11's blacklist screen in Settings.
 */
public class CallSettingsActivity extends PreferenceActivity
        implements Preference.OnPreferenceChangeListener {

    private static final String BUTTON_T9_SEARCH_INPUT_LOCALE = "button_t9_search_input";
    private static final String BUTTON_INCOMING_CALL_STYLE = "button_incoming_call_style";
    private static final String SWITCH_ENABLE_FORWARD_LOOKUP = "switch_enable_forward_lookup";
    private static final String SWITCH_ENABLE_PEOPLE_LOOKUP = "switch_enable_people_lookup";
    private static final String SWITCH_ENABLE_REVERSE_LOOKUP = "switch_enable_reverse_lookup";
    private static final String BUTTON_CHOOSE_FORWARD_LOOKUP_PROVIDER =
            "button_choose_forward_lookup_provider";
    private static final String BUTTON_CHOOSE_PEOPLE_LOOKUP_PROVIDER =
            "button_choose_people_lookup_provider";
    private static final String BUTTON_CHOOSE_REVERSE_LOOKUP_PROVIDER =
            "button_choose_reverse_lookup_provider";
    private static final String BUTTON_BLACKLIST = "button_blacklist";
    private static final String CALL_RECORDING_FORMAT = "call_recording_format";

    // t9 search input locales that we have a custom overlay for
    private static final Locale[] T9_SEARCH_INPUT_LOCALES = new Locale[] {
            new Locale("ko"), new Locale("el"), new Locale("ru"),
            new Locale("he"), new Locale("zh")
    };

    private ListPreference mT9SearchInputLocale;
    private ListPreference mIncomingCallStyle;
    private ListPreference mCallRecordingFormat;
    private CheckBoxPreference mEnableForwardLookup;
    private CheckBoxPreference mEnablePeopleLookup;
    private CheckBoxPreference mEnableReverseLookup;
    private ListPreference mChooseForwardLookupProvider;
    private ListPreference mChoosePeopleLookupProvider;
    private ListPreference mChooseReverseLookupProvider;
    private PreferenceScreen mButtonBlacklist;

    @Override
    protected void onCreate(Bundle icicle) {
        super.onCreate(icicle);
        addPreferencesFromResource(R.xml.cm_call_settings);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
        }

        mT9SearchInputLocale = (ListPreference) findPreference(BUTTON_T9_SEARCH_INPUT_LOCALE);
        mIncomingCallStyle = (ListPreference) findPreference(BUTTON_INCOMING_CALL_STYLE);
        mCallRecordingFormat = (ListPreference) findPreference(CALL_RECORDING_FORMAT);
        mEnableForwardLookup = (CheckBoxPreference) findPreference(SWITCH_ENABLE_FORWARD_LOOKUP);
        mEnablePeopleLookup = (CheckBoxPreference) findPreference(SWITCH_ENABLE_PEOPLE_LOOKUP);
        mEnableReverseLookup = (CheckBoxPreference) findPreference(SWITCH_ENABLE_REVERSE_LOOKUP);
        mChooseForwardLookupProvider =
                (ListPreference) findPreference(BUTTON_CHOOSE_FORWARD_LOOKUP_PROVIDER);
        mChoosePeopleLookupProvider =
                (ListPreference) findPreference(BUTTON_CHOOSE_PEOPLE_LOOKUP_PROVIDER);
        mChooseReverseLookupProvider =
                (ListPreference) findPreference(BUTTON_CHOOSE_REVERSE_LOOKUP_PROVIDER);
        mButtonBlacklist = (PreferenceScreen) findPreference(BUTTON_BLACKLIST);

        initT9SearchInputPreferenceList();
        initReverseLookupProviderList();

        int style = CMSettings.System.getInt(getContentResolver(),
                CMSettings.System.INCOMING_CALL_STYLE,
                CMSettings.System.INCOMING_CALL_STYLE_FULLSCREEN_PHOTO);
        mIncomingCallStyle.setValueIndex(style);

        int format = CMSettings.System.getInt(getContentResolver(),
                CMSettings.System.CALL_RECORDING_FORMAT, 0);
        mCallRecordingFormat.setValue(String.valueOf(format));

        for (Preference p : new Preference[] { mT9SearchInputLocale, mIncomingCallStyle,
                mCallRecordingFormat, mEnableForwardLookup, mEnablePeopleLookup,
                mEnableReverseLookup, mChooseForwardLookupProvider,
                mChoosePeopleLookupProvider, mChooseReverseLookupProvider }) {
            p.setOnPreferenceChangeListener(this);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        restoreLookupProviderSwitches();
        restoreLookupProviders();
        updateBlacklistSummary();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onPreferenceTreeClick(PreferenceScreen screen, Preference preference) {
        if (preference == mButtonBlacklist) {
            TelecomManager tm = getSystemService(TelecomManager.class);
            try {
                startActivity(tm.createManageBlockedNumbersIntent());
            } catch (ActivityNotFoundException | SecurityException e) {
                // No blocked-numbers screen on this build.
            }
            return true;
        }
        return super.onPreferenceTreeClick(screen, preference);
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object objValue) {
        if (preference == mIncomingCallStyle) {
            int index = mIncomingCallStyle.findIndexOfValue((String) objValue);
            CMSettings.System.putInt(getContentResolver(),
                    CMSettings.System.INCOMING_CALL_STYLE, index);
        } else if (preference == mCallRecordingFormat) {
            int value = Integer.valueOf((String) objValue);
            CMSettings.System.putInt(getContentResolver(),
                    CMSettings.System.CALL_RECORDING_FORMAT, value);
        } else if (preference == mEnableForwardLookup
                || preference == mEnablePeopleLookup
                || preference == mEnableReverseLookup) {
            saveLookupProviderSwitch(preference, (Boolean) objValue);
        } else if (preference == mChooseForwardLookupProvider
                || preference == mChoosePeopleLookupProvider
                || preference == mChooseReverseLookupProvider) {
            saveLookupProviderSetting(preference, (String) objValue);
        } else if (preference == mT9SearchInputLocale) {
            saveT9SearchInputLocale((String) objValue);
        }
        return true;
    }

    private void updateBlacklistSummary() {
        mButtonBlacklist.setSummary(BlacklistUtils.isBlacklistEnabled(this)
                ? R.string.blacklist_summary : R.string.blacklist_summary_disabled);
    }

    private void initT9SearchInputPreferenceList() {
        int len = T9_SEARCH_INPUT_LOCALES.length + 1;
        String[] entries = new String[len];
        String[] values = new String[len];

        entries[0] = getString(R.string.t9_search_input_locale_default);
        values[0] = "";

        // add locales programatically so we can use locale.getDisplayName
        for (int i = 0; i < T9_SEARCH_INPUT_LOCALES.length; i++) {
            Locale locale = T9_SEARCH_INPUT_LOCALES[i];
            entries[i + 1] = locale.getDisplayName();
            values[i + 1] = locale.toString();
        }

        mT9SearchInputLocale.setEntries(entries);
        mT9SearchInputLocale.setEntryValues(values);

        String settingsT9Locale = CMSettings.System.getString(getContentResolver(),
                CMSettings.System.T9_SEARCH_INPUT_LOCALE);
        mT9SearchInputLocale.setValue(settingsT9Locale != null ? settingsT9Locale : "");
    }

    private void initReverseLookupProviderList() {
        String[] reverseLookupNames = getResources().getStringArray(
                R.array.reverse_lookup_provider_names);
        String[] reverseLookupProviders = getResources().getStringArray(
                R.array.reverse_lookup_providers);
        String cyngnProviderPackage = getString(R.string.cyngn_reverse_lookup_provider_package);
        if (isPackageInstalled(cyngnProviderPackage)) {
            String[] names = new String[reverseLookupNames.length + 1];
            String[] providers = new String[reverseLookupProviders.length + 1];
            System.arraycopy(reverseLookupNames, 0, names, 0, reverseLookupNames.length);
            System.arraycopy(reverseLookupProviders, 0, providers, 0,
                    reverseLookupProviders.length);
            names[names.length - 1] = getString(R.string.cyngn_reverse_lookup_provider_name);
            providers[providers.length - 1] =
                    getString(R.string.cyngn_reverse_lookup_provider_value);
            reverseLookupNames = names;
            reverseLookupProviders = providers;
        }
        mChooseReverseLookupProvider.setEntries(reverseLookupNames);
        mChooseReverseLookupProvider.setEntryValues(reverseLookupProviders);
    }

    private boolean isPackageInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void saveT9SearchInputLocale(String newT9Locale) {
        String lastT9Locale = CMSettings.System.getString(getContentResolver(),
                CMSettings.System.T9_SEARCH_INPUT_LOCALE);
        if (!TextUtils.equals(lastT9Locale, newT9Locale)) {
            CMSettings.System.putString(getContentResolver(),
                    CMSettings.System.T9_SEARCH_INPUT_LOCALE, newT9Locale);
        }
    }

    private void saveLookupProviderSwitch(Preference pref, Boolean newValue) {
        String key;
        if (pref == mEnableForwardLookup) {
            key = CMSettings.System.ENABLE_FORWARD_LOOKUP;
        } else if (pref == mEnablePeopleLookup) {
            key = CMSettings.System.ENABLE_PEOPLE_LOOKUP;
        } else if (pref == mEnableReverseLookup) {
            key = CMSettings.System.ENABLE_REVERSE_LOOKUP;
        } else {
            return;
        }
        CMSettings.System.putInt(getContentResolver(), key, newValue ? 1 : 0);
    }

    private void restoreLookupProviderSwitches() {
        mEnableForwardLookup.setChecked(CMSettings.System.getInt(getContentResolver(),
                CMSettings.System.ENABLE_FORWARD_LOOKUP, 1) != 0);
        mEnablePeopleLookup.setChecked(CMSettings.System.getInt(getContentResolver(),
                CMSettings.System.ENABLE_PEOPLE_LOOKUP, 1) != 0);
        mEnableReverseLookup.setChecked(CMSettings.System.getInt(getContentResolver(),
                CMSettings.System.ENABLE_REVERSE_LOOKUP, 1) != 0);
    }

    private void restoreLookupProvider(ListPreference pref, String key) {
        String provider = CMSettings.System.getString(getContentResolver(), key);
        if (provider == null) {
            pref.setValueIndex(0);
            saveLookupProviderSetting(pref, pref.getEntryValues()[0].toString());
        } else {
            pref.setValue(provider);
        }
    }

    private void restoreLookupProviders() {
        restoreLookupProvider(mChooseForwardLookupProvider,
                CMSettings.System.FORWARD_LOOKUP_PROVIDER);
        restoreLookupProvider(mChoosePeopleLookupProvider,
                CMSettings.System.PEOPLE_LOOKUP_PROVIDER);
        restoreLookupProvider(mChooseReverseLookupProvider,
                CMSettings.System.REVERSE_LOOKUP_PROVIDER);
    }

    private void saveLookupProviderSetting(Preference pref, String newValue) {
        String key;
        if (pref == mChooseForwardLookupProvider) {
            key = CMSettings.System.FORWARD_LOOKUP_PROVIDER;
        } else if (pref == mChoosePeopleLookupProvider) {
            key = CMSettings.System.PEOPLE_LOOKUP_PROVIDER;
        } else if (pref == mChooseReverseLookupProvider) {
            key = CMSettings.System.REVERSE_LOOKUP_PROVIDER;
        } else {
            return;
        }
        CMSettings.System.putString(getContentResolver(), key, newValue);
    }
}
