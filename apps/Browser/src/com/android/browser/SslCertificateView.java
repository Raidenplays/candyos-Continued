/*
 * Copyright (C) 2006 The Android Open Source Project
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
import android.net.http.SslCertificate;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateEncodingException;
import java.security.cert.X509Certificate;
import java.util.Date;

/**
 * CandyOS: 4.4's SslCertificate.inflateCertificateView(), which was hidden ("Used by
 * Browser and Settings"), moved into the Browser with its layout (res/layout/
 * ssl_certificate.xml) and strings (fw_*). The code is 4.4's; only the certificate now
 * comes from the public getX509Certificate().
 */
final class SslCertificateView {

    private SslCertificateView() {}

    static View inflate(Context context, SslCertificate certificate) {
        LayoutInflater factory = LayoutInflater.from(context);
        X509Certificate x509Certificate = certificate.getX509Certificate();

        View certificateView = factory.inflate(R.layout.ssl_certificate, null);

        // issued to:
        SslCertificate.DName issuedTo = certificate.getIssuedTo();
        if (issuedTo != null) {
            ((TextView) certificateView.findViewById(R.id.to_common))
                    .setText(issuedTo.getCName());
            ((TextView) certificateView.findViewById(R.id.to_org))
                    .setText(issuedTo.getOName());
            ((TextView) certificateView.findViewById(R.id.to_org_unit))
                    .setText(issuedTo.getUName());
        }
        // serial number:
        ((TextView) certificateView.findViewById(R.id.serial_number))
                .setText(getSerialNumber(x509Certificate));

        // issued by:
        SslCertificate.DName issuedBy = certificate.getIssuedBy();
        if (issuedBy != null) {
            ((TextView) certificateView.findViewById(R.id.by_common))
                    .setText(issuedBy.getCName());
            ((TextView) certificateView.findViewById(R.id.by_org))
                    .setText(issuedBy.getOName());
            ((TextView) certificateView.findViewById(R.id.by_org_unit))
                    .setText(issuedBy.getUName());
        }

        // issued on:
        String issuedOn = formatCertificateDate(context, certificate.getValidNotBeforeDate());
        ((TextView) certificateView.findViewById(R.id.issued_on))
                .setText(issuedOn);

        // expires on:
        String expiresOn = formatCertificateDate(context, certificate.getValidNotAfterDate());
        ((TextView) certificateView.findViewById(R.id.expires_on))
                .setText(expiresOn);

        // fingerprints:
        ((TextView) certificateView.findViewById(R.id.sha256_fingerprint))
                .setText(getDigest(x509Certificate, "SHA256"));
        ((TextView) certificateView.findViewById(R.id.sha1_fingerprint))
                .setText(getDigest(x509Certificate, "SHA1"));

        return certificateView;
    }

    private static String getSerialNumber(X509Certificate x509Certificate) {
        if (x509Certificate == null) {
            return "";
        }
        BigInteger serialNumber = x509Certificate.getSerialNumber();
        if (serialNumber == null) {
            return "";
        }
        return fingerprint(serialNumber.toByteArray());
    }

    private static String getDigest(X509Certificate x509Certificate, String algorithm) {
        if (x509Certificate == null) {
            return "";
        }
        try {
            byte[] bytes = x509Certificate.getEncoded();
            MessageDigest md = MessageDigest.getInstance(algorithm);
            byte[] digest = md.digest(bytes);
            return fingerprint(digest);
        } catch (CertificateEncodingException ignored) {
            return "";
        } catch (NoSuchAlgorithmException ignored) {
            return "";
        }
    }

    private static final String fingerprint(byte[] bytes) {
        if (bytes == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            // CandyOS: libcore's IntegralToString.appendByteAsHex(sb, b, true), upper case.
            sb.append(String.format("%02X", bytes[i] & 0xff));
            if (i+1 != bytes.length) {
                sb.append(':');
            }
        }
        return sb.toString();
    }

    private static String formatCertificateDate(Context context, Date certificateDate) {
        if (certificateDate == null) {
            return "";
        }
        return DateFormat.getDateFormat(context).format(certificateDate);
    }
}
