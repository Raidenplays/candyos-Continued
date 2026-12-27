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

package com.android.browser;

import android.webkit.WebView;

/**
 * CandyOS: the WebView methods 4.4's Browser called that were hidden from apps, answered
 * the way 4.4's own Chromium WebView answered them.
 */
final class WebViewCompat {

    private WebViewCompat() {}

    /**
     * WebView.getVisibleTitleHeight(). The embedded title bar went with the old WebKit
     * WebView; 4.4's Chromium WebView always returned 0, and the Browser draws its title
     * bar over the page.
     */
    static int getVisibleTitleHeight(WebView view) {
        return 0;
    }

    /** WebView.getContentWidth(): the page width in CSS pixels. */
    static int getContentWidth(WebView view) {
        if (view instanceof BrowserWebView) {
            return ((BrowserWebView) view).getContentWidthCss();
        }
        return view.getWidth();
    }

    /** WebView.getTouchIconUrl(): the last touch icon the page announced. */
    static String getTouchIconUrl(WebView view) {
        if (view instanceof BrowserWebView) {
            return ((BrowserWebView) view).getTouchIconUrl();
        }
        return null;
    }
}
