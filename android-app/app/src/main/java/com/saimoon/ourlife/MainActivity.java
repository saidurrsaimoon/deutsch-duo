package com.saimoon.ourlife;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.media.MediaScannerConnection;
import android.util.Base64;
import android.widget.Toast;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.ServiceWorkerController;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQUEST = 4102;
    private static final int NOTIFICATION_REQUEST = 7001;
    private static final int STORAGE_PERMISSION_REQUEST = 7002;
    private static final String PROJECT = "deutsch-duo-8f489";
    private static final String HOME_URL = "https://saidurrsaimoon.github.io/deutsch-duo/";

    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private String pendingUid;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean lastOnline;
    private String pendingPhotoBase64;
    private String pendingPhotoName;
    private String pendingPhotoMime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(27, 15, 31));
        getWindow().setNavigationBarColor(Color.rgb(27, 15, 31));
        initFirebase();

        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        lastOnline = isOnline();
        startNetworkMonitor();

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(27, 15, 31));
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setUserAgentString(settings.getUserAgentString() + " OurLifeApp/2.0");
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setSupportMultipleWindows(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setCacheMode(lastOnline ? WebSettings.LOAD_NO_CACHE : WebSettings.LOAD_CACHE_ELSE_NETWORK);
        settings.setSupportZoom(false);

        // Keep the site's service-worker app shell available for offline launches.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                ServiceWorkerController controller = ServiceWorkerController.getInstance();
                controller.getServiceWorkerWebSettings().setBlockNetworkLoads(false);
                controller.getServiceWorkerWebSettings().setCacheMode(
                    lastOnline ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_CACHE_ELSE_NETWORK
                );
            } catch (Exception ignored) {}
        }

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);
        webView.addJavascriptInterface(new PushBridge(), "OurLifeAndroid");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String host = uri.getHost();
                if ("saidurrsaimoon.github.io".equalsIgnoreCase(host)) return false;
                if ("https".equalsIgnoreCase(uri.getScheme())) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (ActivityNotFoundException ignored) {}
                    return true;
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                refreshNetworkState();
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), FILE_CHOOSER_REQUEST);
                    return true;
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        if (savedInstanceState == null) {
            webView.loadUrl(startUrl(getIntent()));
        } else {
            webView.restoreState(savedInstanceState);
        }
    }

    private String startUrl(Intent intent) {
        if (intent != null && (intent.getBooleanExtra("open_chat", false) || "OPEN_CHAT".equals(intent.getAction()))) return HOME_URL + "?page=chat";
        Uri data = intent == null ? null : intent.getData();
        if (data != null && "saidurrsaimoon.github.io".equalsIgnoreCase(data.getHost())) {
            return data.toString();
        }
        return HOME_URL;
    }

    private void initFirebase() {
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseOptions options = new FirebaseOptions.Builder()
                .setApiKey("AIzaSyBwsCFD4YzcoCD_vbEHm5jfxStzcdamLHU")
                .setApplicationId("1:660528509397:android:03d9d4897ccd5f88818d5c")
                .setProjectId(PROJECT)
                .setGcmSenderId("660528509397")
                .build();
            FirebaseApp.initializeApp(this, options);
        }
        FirebaseMessaging.getInstance().setAutoInitEnabled(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                "our_little_life_messages",
                "Our Life messages",
                NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Private chat messages from Saimoon and Nadiya");
            channel.enableVibration(true);
            channel.setLightColor(Color.rgb(255, 130, 179));
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private boolean isOnline() {
        if (connectivityManager == null) return false;
        try {
            Network active = connectivityManager.getActiveNetwork();
            NetworkCapabilities caps = active == null ? null : connectivityManager.getNetworkCapabilities(active);
            return caps != null
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception ignored) {
            return false;
        }
    }

    private void startNetworkMonitor() {
        if (connectivityManager == null) return;
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) { refreshNetworkState(); }
            @Override public void onLost(Network network) { refreshNetworkState(); }
            @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                refreshNetworkState();
            }
        };
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connectivityManager.registerDefaultNetworkCallback(networkCallback);
            } else {
                NetworkRequest request = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
                connectivityManager.registerNetworkCallback(request, networkCallback);
            }
        } catch (Exception ignored) {}
    }

    private void refreshNetworkState() {
        final boolean online = isOnline();
        final boolean changed = online != lastOnline;
        lastOnline = online;
        if (webView == null) return;
        webView.post(() -> {
            if (webView == null) return;
            int cacheMode = online ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_CACHE_ELSE_NETWORK;
            webView.getSettings().setCacheMode(cacheMode);
            webView.setNetworkAvailable(online);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    ServiceWorkerController.getInstance().getServiceWorkerWebSettings().setCacheMode(cacheMode);
                } catch (Exception ignored) {}
            }
            if (changed) {
                String event = online ? "online" : "offline";
                webView.evaluateJavascript("window.dispatchEvent(new Event('" + event + "'))", null);
            }
        });
    }

    private class PushBridge {
        @JavascriptInterface
        public void enablePush(String uid) {
            if (uid == null || !uid.matches("R0xCX48rkDa9VyyK7tDkyyH5qIk1|lGnuAexcJzaJLMsIjYKeR4bzyXJ3")) {
                notifyWebError("This account is not allowed to register notifications.");
                return;
            }
            pendingUid = uid;
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(
                        MainActivity.this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFICATION_REQUEST
                    );
                } else {
                    registerNativeToken();
                }
            });
        }

        @JavascriptInterface
        public void savePhotoDataUrl(String dataUrl, String fileName) {
            if (dataUrl == null || !dataUrl.startsWith("data:image/") || !dataUrl.contains(",")) {
                showSaveToast("This photo format cannot be saved.");
                return;
            }
            String header = dataUrl.substring(0, dataUrl.indexOf(','));
            String mime = header.substring(5, header.indexOf(';') > 5 ? header.indexOf(';') : header.length());
            String encoded = dataUrl.substring(dataUrl.indexOf(',') + 1);
            String safeName = safePhotoName(fileName);
            runOnUiThread(() -> saveImageData(encoded, safeName, mime));
        }

        @JavascriptInterface
        public void savePhotoUrl(String url, String fileName) {
            runOnUiThread(() -> downloadImageUrl(url, safePhotoName(fileName)));
        }
    }

    private String safePhotoName(String name) {
        String value = name == null ? "our-life-photo.jpg" : name.replaceAll("[^A-Za-z0-9._-]", "-");
        if (value.isEmpty()) value = "our-life-photo.jpg";
        if (!value.contains(".")) value += ".jpg";
        return value;
    }

    private void saveImageData(String encoded, String fileName, String mimeType) {
        if (Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            pendingPhotoBase64 = encoded;
            pendingPhotoName = fileName;
            pendingPhotoMime = mimeType;
            ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                STORAGE_PERMISSION_REQUEST
            );
            return;
        }
        try {
            byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Our Life");
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new IllegalStateException("Could not create a gallery photo.");
                try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                    if (output == null) throw new IllegalStateException("Could not open the photo destination.");
                    output.write(bytes);
                    output.flush();
                }
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(uri, ready, null, null);
            } else {
                File folder = new File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "Our Life"
                );
                if (!folder.exists() && !folder.mkdirs()) throw new IllegalStateException("Could not create the photo folder.");
                File outputFile = new File(folder, fileName);
                try (FileOutputStream output = new FileOutputStream(outputFile)) {
                    output.write(bytes);
                    output.flush();
                }
                MediaScannerConnection.scanFile(this, new String[]{outputFile.getAbsolutePath()}, new String[]{mimeType}, null);
            }
            showSaveToast("Photo saved to Pictures / Our Life.");
        } catch (Exception error) {
            showSaveToast("Could not save photo: " + error.getMessage());
        }
    }

    private void downloadImageUrl(String url, String fileName) {
        try {
            Uri uri = Uri.parse(url);
            String scheme = uri.getScheme();
            if (uri.getHost() == null || !("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))) {
                throw new IllegalArgumentException("This photo link is not valid.");
            }
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) throw new IllegalStateException("Download service is unavailable.");
            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setTitle(fileName);
            request.setDescription("Saving a photo from Our Life");
            request.setMimeType("image/*");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_PICTURES, "Our Life/" + fileName);
            request.setAllowedOverMetered(true);
            request.setAllowedOverRoaming(true);
            manager.enqueue(request);
            showSaveToast("Photo download started. Check Pictures / Our Life.");
        } catch (Exception error) {
            showSaveToast("Could not download photo: " + error.getMessage());
        }
    }

    private void showSaveToast(String message) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show());
    }

    private void registerNativeToken() {
        FirebaseMessaging.getInstance().getToken()
            .addOnSuccessListener(token -> notifyWebToken(token))
            .addOnFailureListener(e -> notifyWebError("Could not get this phone's notification token: " + e.getMessage()));
    }

    private void notifyWebToken(String token) {
        if (webView != null) runOnUiThread(() -> webView.evaluateJavascript(
            "window.onNativePushToken && window.onNativePushToken(" + JSONObject.quote(token) + ")", null
        ));
    }

    private void notifyWebError(String message) {
        if (webView != null) runOnUiThread(() -> webView.evaluateJavascript(
            "window.onNativePushError && window.onNativePushError(" + JSONObject.quote(message) + ")", null
        ));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == NOTIFICATION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                registerNativeToken();
            } else {
                notifyWebError("Phone notification permission was denied.");
            }
        } else if (requestCode == STORAGE_PERMISSION_REQUEST) {
            String encoded = pendingPhotoBase64;
            String name = pendingPhotoName;
            String mime = pendingPhotoMime;
            pendingPhotoBase64 = null;
            pendingPhotoName = null;
            pendingPhotoMime = null;
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED && encoded != null) {
                saveImageData(encoded, name, mime);
            } else {
                showSaveToast("Storage permission was denied. The photo was not saved.");
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (webView != null && intent != null && (intent.getBooleanExtra("open_chat", false) || "OPEN_CHAT".equals(intent.getAction()))) {
            webView.loadUrl(HOME_URL + "?page=chat");
        } else if (webView != null && intent != null && intent.getData() != null) {
            webView.loadUrl(startUrl(intent));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshNetworkState();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCallback = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    public void onBackPressed() {
        if (webView == null) {
            super.onBackPressed();
            return;
        }
        webView.evaluateJavascript(
            "(function(){if(document.body&&document.body.classList.contains('chatmode')){var b=document.querySelector('.chead [data-tab=\\\"hub\\\"]');if(b){b.click();return 'chat';}}return 'other';})()",
            value -> {
                if (!"\"chat\"".equals(value)) {
                    if (webView != null && webView.canGoBack()) webView.goBack();
                    else finish();
                }
            }
        );
    }

    @Override
    protected void onDestroy() {
        if (fileCallback != null) {
            fileCallback.onReceiveValue(null);
            fileCallback = null;
        }
        if (connectivityManager != null && networkCallback != null) {
            try { connectivityManager.unregisterNetworkCallback(networkCallback); } catch (Exception ignored) {}
        }
        if (webView != null) {
            webView.removeJavascriptInterface("OurLifeAndroid");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
