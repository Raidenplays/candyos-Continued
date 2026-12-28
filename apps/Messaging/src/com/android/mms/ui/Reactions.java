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

package com.android.mms.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CandyOS: shows the reactions other phones send as plain texts ("Loved “Same”",
 * "Reacted 👍 to “…”") as a small badge on the message they react to, instead of as a
 * message of their own. Read-only: nothing is sent.
 *
 * <p>When an iPhone (Tapbacks) or Google Messages reacts to a message over SMS/MMS, the other
 * side gets a text naming the reaction and quoting the message. This class parses those texts
 * ({@link #parse}) and, given a conversation in order, works out which message each one points
 * at ({@link Index}). A reaction whose message can't be found stays an ordinary message, so
 * nothing ever disappears.
 */
public final class Reactions {

    /** One reaction text, parsed. */
    public static final class Reaction {
        /** The badge: an emoji. */
        public final String emoji;
        /** The quoted message text, or null for "an image" and the like. */
        public final String quoted;
        /** It takes the sender's reaction away ("Removed a heart from …"). */
        public final boolean removal;

        Reaction(String emoji, String quoted, boolean removal) {
            this.emoji = emoji;
            this.quoted = quoted;
            this.removal = removal;
        }
    }

    private static final String Q_OPEN = "[\"“”„«]";
    private static final String Q_CLOSE = "[\"”“»]";

    // iPhone Tapbacks: Loved “…”, Liked, Disliked, Laughed at, Emphasized, Questioned
    private static final Pattern TAPBACK = Pattern.compile(
            "^(Loved|Liked|Disliked|Laughed at|Emphasized|Questioned) " + Q_OPEN + "(.*)"
            + Q_CLOSE + "\\s*$", Pattern.DOTALL);
    // ... on a picture or other attachment: Loved an image
    private static final Pattern TAPBACK_ATTACHMENT = Pattern.compile(
            "^(Loved|Liked|Disliked|Laughed at|Emphasized|Questioned) "
            + "(an image|a photo|a movie|a video|an attachment|an audio message|a sticker)\\s*$");
    // Removed a heart from “…”
    private static final Pattern TAPBACK_REMOVED = Pattern.compile(
            "^Removed (a heart|a like|a dislike|a laugh|an exclamation|a question mark|an emphasis)"
            + " from " + Q_OPEN + "(.*)" + Q_CLOSE + "\\s*$", Pattern.DOTALL);
    // Google Messages, and iPhone emoji Tapbacks: Reacted 😂 to “…” / Removed 😂 from “…”
    private static final Pattern EMOJI_REACTED = Pattern.compile(
            "^Reacted (\\S{1,16}) to " + Q_OPEN + "(.*)" + Q_CLOSE + "\\s*$", Pattern.DOTALL);
    private static final Pattern EMOJI_REMOVED = Pattern.compile(
            "^Removed (\\S{1,16}) from " + Q_OPEN + "(.*)" + Q_CLOSE + "\\s*$", Pattern.DOTALL);

    private static String tapbackEmoji(String verb) {
        switch (verb) {
            case "Loved": case "a heart": return "\u2764\uFE0F";           // ❤️
            case "Liked": case "a like": return "\uD83D\uDC4D";            // 👍
            case "Disliked": case "a dislike": return "\uD83D\uDC4E";      // 👎
            case "Laughed at": case "a laugh": return "\uD83D\uDE02";      // 😂
            case "Emphasized": case "an exclamation": case "an emphasis":
                return "\u203C\uFE0F";                                     // ‼️
            case "Questioned": case "a question mark": return "\u2753";    // ❓
            default: return null;
        }
    }

    /** Parses a message body, or returns null when it isn't a reaction text. */
    public static Reaction parse(String body) {
        if (body == null || body.length() < 8 || body.length() > 2000) return null;
        Matcher m = TAPBACK.matcher(body);
        if (m.matches()) return new Reaction(tapbackEmoji(m.group(1)), m.group(2), false);
        m = TAPBACK_ATTACHMENT.matcher(body);
        if (m.matches()) return new Reaction(tapbackEmoji(m.group(1)), null, false);
        m = TAPBACK_REMOVED.matcher(body);
        if (m.matches()) return new Reaction(tapbackEmoji(m.group(1)), m.group(2), true);
        m = EMOJI_REACTED.matcher(body);
        if (m.matches()) return new Reaction(m.group(1), m.group(2), false);
        m = EMOJI_REMOVED.matcher(body);
        if (m.matches()) return new Reaction(m.group(1), m.group(2), true);
        return null;
    }

    /** Spaces, quotes and case don't decide a match. */
    static String normalize(String s) {
        if (s == null) return "";
        return s.replace('\u2019', '\'').replace('\u2018', '\'')
                .replaceAll("\\s+", " ").trim().toLowerCase();
    }

    /** iPhones shorten long quotes and end them with an ellipsis. */
    static boolean quoteMatches(String quoted, String body) {
        String q = normalize(quoted);
        String b = normalize(body);
        if (q.isEmpty()) return false;
        if (q.equals(b)) return true;
        String prefix = null;
        if (q.endsWith("\u2026")) prefix = q.substring(0, q.length() - 1).trim();
        else if (q.endsWith("...")) prefix = q.substring(0, q.length() - 3).trim();
        return prefix != null && prefix.length() >= 3 && b.startsWith(prefix);
    }

    /** One row of a conversation, oldest first, as the index needs it. */
    public static final class Row {
        final long key;            // MessageListAdapter's cache key (-id for MMS)
        final String body;         // text, or null if not known
        final boolean attachment;  // MMS with a picture or other attachment
        final String sender;       // who sent it (address), "" for me

        public Row(long key, String body, boolean attachment, String sender) {
            this.key = key;
            this.body = body;
            this.attachment = attachment;
            this.sender = sender != null ? sender : "";
        }
    }

    /**
     * Which rows are reactions to hide, and the badge of each message reacted to. Each sender
     * has at most one reaction per message (a new one replaces theirs, as on an iPhone).
     */
    public static final class Index {
        private final java.util.HashSet<Integer> mHidden = new java.util.HashSet<Integer>();
        private final java.util.HashMap<Long, LinkedHashMap<String, String>> mByTarget =
                new java.util.HashMap<Long, LinkedHashMap<String, String>>();

        public static final Index EMPTY = new Index();

        public static Index build(List<Row> rows) {
            Index index = new Index();
            for (int i = 0; i < rows.size(); i++) {
                Row row = rows.get(i);
                Reaction r = parse(row.body);
                if (r == null || r.emoji == null) continue;
                int target = -1;
                for (int j = i - 1; j >= 0 && j >= i - 500; j--) {
                    Row t = rows.get(j);
                    if (index.mHidden.contains(j) || parse(t.body) != null) continue;
                    if (r.quoted == null ? t.attachment : quoteMatches(r.quoted, t.body)) {
                        target = j;
                        break;
                    }
                }
                if (target < 0) continue; // nothing to attach it to: leave it a message
                index.mHidden.add(i);
                long key = rows.get(target).key;
                LinkedHashMap<String, String> who = index.mByTarget.get(key);
                if (who == null) {
                    who = new LinkedHashMap<String, String>();
                    index.mByTarget.put(key, who);
                }
                if (r.removal) {
                    who.remove(row.sender);
                } else {
                    who.remove(row.sender); // keep the newest last
                    who.put(row.sender, r.emoji);
                }
            }
            return index;
        }

        public boolean isHidden(int position) {
            return mHidden.contains(position);
        }

        public int hiddenCount() {
            return mHidden.size();
        }

        /** "❤️", "❤️ 👍", "❤️2 😂": the badge for a message, or null for none. */
        public String badgeFor(long key) {
            LinkedHashMap<String, String> who = mByTarget.get(key);
            if (who == null || who.isEmpty()) return null;
            LinkedHashMap<String, Integer> counts = new LinkedHashMap<String, Integer>();
            for (String emoji : who.values()) {
                Integer n = counts.get(emoji);
                counts.put(emoji, n == null ? 1 : n + 1);
            }
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(e.getKey());
                if (e.getValue() > 1) sb.append(e.getValue());
            }
            return sb.toString();
        }

        /** The reactors for a message, for its accessibility description. */
        public int countFor(long key) {
            LinkedHashMap<String, String> who = mByTarget.get(key);
            return who == null ? 0 : who.size();
        }
    }

    private Reactions() {}
}
