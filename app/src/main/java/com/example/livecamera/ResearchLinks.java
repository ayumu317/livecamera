package com.example.livecamera;

import android.app.Activity;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.View;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class ResearchLinks {
    private ResearchLinks() {}

    static String publisher(String url) {
        try {
            URI uri = URI.create(url);
            if (!"https".equals(uri.getScheme()) || uri.getUserInfo() != null || uri.getPort() != -1 ||
                    uri.getHost() == null || !uri.getHost().matches("[A-Za-z0-9.-]+\\.[a-zA-Z]{2,}")) return "";
            return uri.getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        } catch (RuntimeException ignored) { return ""; }
    }

    static List<String> sources(JsonObject work) {
        List<String> urls = new ArrayList<>();
        add(urls, work.get("landmark_source_url"));
        if (work.has("research_links") && work.get("research_links").isJsonArray()) {
            for (JsonElement link : work.getAsJsonArray("research_links")) add(urls, link);
        }
        return urls;
    }

    private static void add(List<String> urls, JsonElement link) {
        if (urls.size() >= 4 || link == null || !link.isJsonPrimitive() || !link.getAsJsonPrimitive().isString()) return;
        String url = link.getAsString();
        if (!publisher(url).isEmpty() && !urls.contains(url)) urls.add(url);
    }

    static String caption(List<String> urls) {
        return urls.size() == 1 ? "查看来源 · " + publisher(urls.get(0)) + " ↗" : "查看 " + urls.size() + " 条来源 ↗";
    }

    static void open(Activity activity, List<String> urls) {
        if (urls.size() == 1) {
            PilgrimSheetUiKit.openExternalUrl(activity, urls.get(0));
            return;
        }
        String[] hosts = new String[urls.size()];
        for (int i = 0; i < urls.size(); i++) hosts[i] = publisher(urls.get(i));
        new MaterialAlertDialogBuilder(activity).setTitle("查看资料来源")
                .setItems(hosts, (dialog, index) -> PilgrimSheetUiKit.openExternalUrl(activity, urls.get(index)))
                .setNegativeButton("取消", null).show();
    }

    static void appendLink(SpannableStringBuilder body, int start, int end, String label, String url) {
        String site = publisher(url);
        if (site.isEmpty() || !label.equals("来源 · " + site)) return;
        body.setSpan(new ClickableSpan() {
            @Override public void onClick(View view) {
                if (view.getContext() instanceof Activity)
                    PilgrimSheetUiKit.openExternalUrl((Activity)view.getContext(), url);
                else {
                    try {
                        view.getContext().startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (RuntimeException ignored) { }
                }
            }
        }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    static void enable(TextView view) {
        CharSequence text = view.getText();
        if (text instanceof Spanned && ((Spanned) text).getSpans(0, text.length(), ClickableSpan.class).length > 0)
            view.setMovementMethod(LinkMovementMethod.getInstance());
    }
}
