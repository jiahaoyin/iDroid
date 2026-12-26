// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

public class UpdateSiteTest {
    public static void main(String[] args) {
        // The tag in the address a redirect gives.
        String page = "https://github.com/jiahaoyin/iDroid/releases/tag/";
        if (UpdateSite.tagOf("https://github.com/tiann/iDroid/releases/tag/v0.9") != null)
            throw new AssertionError("official repository must not be accepted");
        if (!"v0.9".equals(UpdateSite.tagOf(page + "v0.9"))) throw new AssertionError();
        if (!"v0.9".equals(UpdateSite.tagOf(page + "v0.9?foo=bar#x"))) throw new AssertionError();
        if (!"v0.9".equals(UpdateSite.tagOf("/jiahaoyin/iDroid/releases/tag/v0.9"))) throw new AssertionError();
        if (!"v0.10".equals(UpdateSite.tagOf(page + "v0.10/"))) throw new AssertionError();
        for (String none : new String[] {null, "", "https://github.com/jiahaoyin/iDroid/releases", page,
                "https://github.com/other/iDroid/releases/tag/v0.9", "https://github.com/jiahaoyin/iDroid/releases/latest"})
            if (UpdateSite.tagOf(none) != null) throw new AssertionError(none);

        // A redirect must name this release page, not merely contain its address.
        String[] valid = {page + "a/b", page + "a/b/#notes?x=1", page + "v0.9#notes?x=1",
                "https://GITHUB.COM/jiahaoyin/iDroid/releases/tag/v0.9",
                "https://github.com:443/jiahaoyin/iDroid/releases/tag/v0.9"};
        String[] tags = {"a/b", "a/b", "v0.9", "v0.9", "v0.9"};
        for (int i = 0; i < valid.length; i++)
            if (!tags[i].equals(UpdateSite.tagOf(valid[i]))) throw new AssertionError(valid[i]);
        for (String none : new String[] {
                "https://example.invalid/?next=" + page + "v0.9",
                "https://example.invalid/#" + page + "v0.9",
                "https://github.com/other/repo?next=" + page + "v0.9",
                "//example.invalid/" + page + "v0.9",
                "//github.com/jiahaoyin/iDroid/releases/tag/v0.9",
                "///jiahaoyin/iDroid/releases/tag/v0.9",
                "http://github.com/jiahaoyin/iDroid/releases/tag/v0.9",
                "https://user@github.com/jiahaoyin/iDroid/releases/tag/v0.9",
                "https://github.com:8443/jiahaoyin/iDroid/releases/tag/v0.9",
                "https://github.com.example.invalid/jiahaoyin/iDroid/releases/tag/v0.9",
                "https://g\u0131thub.com/jiahaoyin/iDroid/releases/tag/v0.9",
                "https://g\u0130thub.com:443/jiahaoyin/iDroid/releases/tag/v0.9",
                page + "v 0.9", page + "v0.9%", page + "../v0.9",
                page + "%2e%2e/v0.9", page + "a//b", page + "%2f", page + "/",
                page + "v0.9%2F", page + "v0.9%2f", page + "a%2Fb",
                page + "v0.9%5C..%5Cv0.8", page + "v0.9%5cfoo",
                page + "v0.9%00", page + "v0.9%0A", page + "v0.9%0D",
                page + "v0.9%7F", page + "v0.9%20", page + "v0.9%C2%A0"})
            if (UpdateSite.tagOf(none) != null) throw new AssertionError(none);

        // Versions as the API's tags and release names gave them.
        if (!"0.9".equals(UpdateSite.versionOfTag("v0.9")) || !"0.10".equals(UpdateSite.versionOfTag("V0.10"))
                || !"0.9".equals(UpdateSite.versionOfTag("0.9")) || UpdateSite.versionOfTag(null) != null)
            throw new AssertionError();
        if (!"0.9-86-gb8ea481".equals(UpdateSite.versionOfTitle("iDroid beta 0.9-86-gb8ea481"))
                || !"1.0".equals(UpdateSite.versionOfTitle("iDroid beta v1.0"))
                || !"".equals(UpdateSite.versionOfTitle(null)) || !"".equals(UpdateSite.versionOfTitle("  ")))
            throw new AssertionError();

        // Addresses by the workflow's naming, each an APK that can be asked for.
        String site = "https://github.com/jiahaoyin/iDroid/releases/";
        if (!UpdateSite.asset("v0.9").equals(site + "download/v0.9/AcePanel-v0.9.apk"))
            throw new AssertionError(UpdateSite.asset("v0.9"));
        if (!UpdateSite.asset(UpdateSite.BETA_TAG).equals(site + "download/beta/AcePanel-beta.apk"))
            throw new AssertionError(UpdateSite.asset(UpdateSite.BETA_TAG));
        if (!UpdateSite.asset("a/b").equals(site + "download/a/b/AcePanel-a-b.apk")) throw new AssertionError();
        if (!UpdateSite.page("v0.9").equals(page + "v0.9") || !UpdateSite.isPage(page + "v0.9", "v0.9")
                || UpdateSite.isPage(page + "v0.9", "v0.8") || UpdateSite.isPage(null, "v0.9"))
            throw new AssertionError();
        if (!UpdateSite.latest().equals(site + "latest") || !UpdateSite.feed().equals("https://github.com/jiahaoyin/iDroid/releases.atom"))
            throw new AssertionError();
        System.out.println("UpdateSite OK");
    }
}
