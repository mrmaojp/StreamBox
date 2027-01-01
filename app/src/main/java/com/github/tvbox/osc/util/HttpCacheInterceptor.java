package com.github.tvbox.osc.util;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 点播配置 / 直播 txt 这类「小体积、少变化」的 GET 资源做磁盘缓存：
 * 1) 命中缓存直接返回，第二次进首页、进直播不用再等网络；
 * 2) 网络失败时回退到上一次的缓存内容，避免整页加载失败。
 * 只缓存以 .json/.txt/.m3u 结尾或直播代理请求，搜索/详情等动态接口不受影响。
 */
public class HttpCacheInterceptor implements Interceptor {

    private static final long TTL = 20 * 60 * 1000L;
    private static final long MAX_BODY = 4 * 1024 * 1024L;

    private final File dir;

    public HttpCacheInterceptor(File dir) {
        this.dir = dir;
        if (!dir.exists()) dir.mkdirs();
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = chain.request();
        if (!"GET".equalsIgnoreCase(request.method())) return chain.proceed(request);
        String url = request.url().toString();
        if (!cacheable(url)) return chain.proceed(request);

        String key = md5(url);
        File bodyFile = new File(dir, key + ".body");
        File timeFile = new File(dir, key + ".time");
        long savedTime = timeFile.exists() ? readLong(timeFile) : 0L;
        boolean hit = bodyFile.exists() && savedTime > 0 && System.currentTimeMillis() - savedTime < TTL;
        if (hit) {
            byte[] data = readAll(bodyFile);
            if (data != null && data.length > 0) return buildCached(request, data);
        }

        try {
            Response response = chain.proceed(request);
            if (response.isSuccessful() && response.body() != null) {
                long len = response.body().contentLength();
                if (len < 0 || len <= MAX_BODY) {
                    byte[] bytes = response.body().bytes();
                    if (bytes.length > 0 && bytes.length <= MAX_BODY) {
                        write(bodyFile, bytes);
                        writeLong(timeFile, System.currentTimeMillis());
                        return response.newBuilder()
                                .body(ResponseBody.create(response.body().contentType(), bytes))
                                .build();
                    }
                }
            }
            return response;
        } catch (IOException e) {
            byte[] data = readAll(bodyFile);
            if (data != null && data.length > 0) return buildCached(request, data);
            throw e;
        }
    }

    private Response buildCached(Request request, byte[] data) {
        return new Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(ResponseBody.create(MediaType.parse("application/json; charset=utf-8"), data))
                .build();
    }

    private boolean cacheable(String url) {
        String u = url.toLowerCase();
        if (u.contains("search") || u.contains("detail") || u.contains("ac=")) return false;
        if (u.endsWith(".json") || u.endsWith(".txt") || u.endsWith(".m3u") || u.endsWith(".m3u8")) return true;
        return u.contains("do=live") || u.contains("type=txt");
    }

    private static String md5(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] bytes = digest.digest(text.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                String hex = Integer.toHexString(b & 0xFF);
                if (hex.length() == 1) sb.append('0');
                sb.append(hex);
            }
            return sb.toString();
        } catch (Throwable th) {
            return String.valueOf(text.hashCode());
        }
    }

    private static byte[] readAll(File file) {
        try {
            long len = file.length();
            if (len <= 0 || len > MAX_BODY) return null;
            InputStream in = new FileInputStream(file);
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) len);
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            in.close();
            return out.toByteArray();
        } catch (Throwable th) {
            return null;
        }
    }

    private static void write(File file, byte[] data) {
        try {
            FileOutputStream fos = new FileOutputStream(file);
            fos.write(data);
            fos.flush();
            fos.close();
        } catch (Throwable ignored) {
        }
    }

    private static long readLong(File file) {
        try {
            byte[] data = readAll(file);
            if (data == null || data.length == 0) return 0L;
            return Long.parseLong(new String(data, "UTF-8").trim());
        } catch (Throwable th) {
            return 0L;
        }
    }

    private static void writeLong(File file, long value) {
        try {
            FileOutputStream fos = new FileOutputStream(file);
            fos.write(String.valueOf(value).getBytes("UTF-8"));
            fos.flush();
            fos.close();
        } catch (Throwable ignored) {
        }
    }
}
