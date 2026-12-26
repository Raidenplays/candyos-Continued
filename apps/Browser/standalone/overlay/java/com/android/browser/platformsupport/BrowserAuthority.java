/*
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

package com.android.browser.platformsupport;

/**
 * CandyOS: the bookmarks provider's authorities in the standalone APK. Every phone has
 * the platform's BookmarkProvider stub on 4.4's authorities, so this build uses its own
 * (standalone/overlay/AndroidManifest.xml and res/xml match).
 */
public final class BrowserAuthority {
    private BrowserAuthority() {}

    public static final String AUTHORITY = "com.android.browser.candyos";
    public static final String LEGACY_AUTHORITY = "candyosbrowser";
}
