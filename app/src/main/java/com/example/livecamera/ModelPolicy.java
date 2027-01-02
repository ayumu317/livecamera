package com.example.livecamera;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.util.Locale;

import okhttp3.OkHttpClient;
import okhttp3.Response;

/** One bounded retry before a chat response is consumed. Never wrap a tool round or a write. */
final class ModelPolicy {
    private ModelPolicy() {}

    static OkHttpClient retryFirstChat(OkHttpClient client) {
        // Android's Cronet interceptor may serve the response without proceeding.
        OkHttpClient.Builder builder = client.newBuilder();
        builder.interceptors().add(0, chain -> {
            Response first = chain.proceed(chain.request());
            if (first.code() != 429) return first;
            String detail = first.peekBody(4096).string().toLowerCase(Locale.ROOT);
            if (detail.contains("insufficient") || detail.contains("quota exceeded")
                    || detail.contains("余额不足") || detail.contains("额度耗尽")) return first;
            String after = first.header("Retry-After");
            if (after != null && !after.matches("[0-5]")) return first;
            first.close();
            int delay = after == null ? 1000 : Integer.parseInt(after) * 1000;
            try {
                for (int elapsed = 0; elapsed < delay && !chain.call().isCanceled(); elapsed += 100)
                    Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException("重试已中断");
            }
            if (chain.call().isCanceled()) throw new InterruptedIOException("已取消");
            return chain.proceed(chain.request());
        });
        return builder.build();
    }

    static String error(String raw, int code) {
        String text = raw == null ? "" : raw.toLowerCase(Locale.ROOT);
        if (text.contains("subscription has ended") || text.contains("subscription_expired")
                || text.contains("订阅已到期") || text.contains("订阅已结束"))
            return "渠道订阅已到期。可续订或改用其他模型，原配置已保留。";
        if (code == 402 || text.contains("insufficient_balance") || text.contains("insufficient balance")
                || text.contains("余额不足")) return "渠道余额不足，请检查计费或改用其他模型。";
        if (text.contains("insufficient_quota") || text.contains("quota exceeded") || text.contains("额度耗尽"))
            return "渠道可用额度不足，请核对用量限制。";
        if (code == 401) return "渠道认证失败，请核对密钥是否有效。";
        if (code == 403) return "渠道拒绝访问，请核对账号权限及模型授权。";
        if (code == 429) return "渠道请求受限，请稍后重试或选择备用模型。";
        if (code == 404) return "渠道接口或模型不存在，请核对地址和模型 ID。";
        if (code == 408 || code == 504) return "模型响应超时，请稍后重试。";
        if (code >= 500) return "模型服务暂时不可用，请稍后重试。";
        return "模型请求失败（HTTP " + code + "），请检查模型和协议设置。";
    }

    static String network(IOException e) {
        return e instanceof SocketTimeoutException ? "连接模型服务超时，请稍后重试。" : "模型连接失败，请检查网络和渠道地址。";
    }

    static String label(AgentModelSettings.ResolvedEndpoint ep, String reported) {
        String channel = ep == null ? "巡礼服务端" : AgentModelSettings.channelName(ep.baseUrl);
        String model = reported == null ? "" : reported.trim();
        if (model.isEmpty() && ep != null) model = ep.modelId;
        if (!model.matches("[A-Za-z0-9._:/@+-]{1,100}")) return channel;
        if (ep != null && !ep.modelId.equals(model))
            return channel + " · " + ep.modelId + " → " + model;
        return channel + " · " + model;
    }
}
