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

import android.content.Context;

import org.apache.http.HttpHost;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.URI;
import java.util.List;

/**
 * CandyOS: android.net.Proxy.getPreferredHttpHost() is hidden. The platform still hands
 * every app the system proxy (and its exclusion list) through the default ProxySelector,
 * so this asks it, and answers in 4.4's form: the proxy as an HttpHost, or null.
 */
final class ProxyCompat {

    private ProxyCompat() {}

    static HttpHost getPreferredHttpHost(Context context, String url) {
        if (url == null) {
            return null;
        }
        // 4.4 accepted a bare host here as well as a URL.
        URI uri = URI.create(url.contains("://") ? url : "http://" + url);
        List<Proxy> proxies = ProxySelector.getDefault().select(uri);
        for (Proxy proxy : proxies) {
            if (proxy.type() == Proxy.Type.HTTP
                    && proxy.address() instanceof InetSocketAddress) {
                InetSocketAddress sa = (InetSocketAddress) proxy.address();
                return new HttpHost(sa.getHostName(), sa.getPort(), "http");
            }
        }
        return null;
    }
}
