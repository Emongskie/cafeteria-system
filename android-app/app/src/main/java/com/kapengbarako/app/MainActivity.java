package com.kapengbarako.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQUEST = 4101;
    private static final String SITE_HOST = "kapeng-barako.onrender.com";
    private static final int COFFEE_DARK = Color.rgb(37, 19, 13);
    private static final int COFFEE_CREAM = Color.rgb(245, 238, 231);

    private FrameLayout root;
    private WebView webView;
    private ProgressBar progressBar;
    private View loadingView;
    private View errorView;
    private TextView errorMessage;
    private ValueCallback<Uri[]> fileChooserCallback;
    private final List<WebView> popupViews = new ArrayList<>();

    @Override
    @SuppressLint("SetJavaScriptEnabled")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(COFFEE_DARK);
        getWindow().setNavigationBarColor(COFFEE_DARK);
        getWindow().getDecorView().setSystemUiVisibility(0);

        root = new FrameLayout(this);
        root.setBackgroundColor(COFFEE_DARK);

        webView = new WebView(this);
        configureWebView(webView, true);
        root.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFC68B55));
        progressBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x33FFFFFF));
        FrameLayout.LayoutParams progressLayout = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.TOP);
        root.addView(progressBar, progressLayout);

        loadingView = buildLoadingView();
        root.addView(loadingView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        errorView = buildErrorView();
        errorView.setVisibility(View.GONE);
        root.addView(errorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        if (savedInstanceState == null) {
            webView.loadUrl(BuildConfig.SHOP_URL);
        } else {
            webView.restoreState(savedInstanceState);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebView(WebView view, boolean mainView) {
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setSupportMultipleWindows(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true);

        view.addJavascriptInterface(new NativeBridge(view), "KapengBarakoNative");
        view.setWebChromeClient(new ShopChromeClient());
        view.setDownloadListener(createDownloadListener());
        view.setWebViewClient(new ShopWebViewClient(mainView));
    }

    private DownloadListener createDownloadListener() {
        return (url, userAgent, contentDisposition, mimeType, contentLength) -> {
            try {
                Uri uri = Uri.parse(url);
                if (!"https".equalsIgnoreCase(uri.getScheme()) || !isTrustedHost(uri.getHost())) {
                    openExternal(uri);
                    return;
                }
                DownloadManager.Request request = new DownloadManager.Request(uri);
                request.setTitle(URLUtil.guessFileName(url, contentDisposition, mimeType));
                request.setDescription("Downloading from Kapeng Barako");
                request.setMimeType(mimeType);
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setAllowedOverMetered(true);
                request.setAllowedOverRoaming(false);
                String cookie = CookieManager.getInstance().getCookie(url);
                if (cookie != null && !cookie.isEmpty()) request.addRequestHeader("Cookie", cookie);
                if (userAgent != null) request.addRequestHeader("User-Agent", userAgent);
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                        URLUtil.guessFileName(url, contentDisposition, mimeType));
                DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                manager.enqueue(request);
                Toast.makeText(this, "Download started. Check your notifications.", Toast.LENGTH_LONG).show();
            } catch (Exception error) {
                Toast.makeText(this, "The file could not be downloaded. Please try again.", Toast.LENGTH_LONG).show();
            }
        };
    }

    private View buildLoadingView() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setBackgroundColor(COFFEE_DARK);
        content.setPadding(dp(28), dp(24), dp(28), dp(24));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        content.addView(logo, new LinearLayout.LayoutParams(dp(152), dp(152)));

        TextView name = new TextView(this);
        name.setText("KAPENG BARAKO");
        name.setTextColor(COFFEE_CREAM);
        name.setTextSize(20);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameParams.topMargin = dp(16);
        content.addView(name, nameParams);

        TextView tagline = new TextView(this);
        tagline.setText("Para sa puso mong GinaGo.");
        tagline.setTextColor(0xFFD4B497);
        tagline.setTextSize(14);
        tagline.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams taglineParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        taglineParams.topMargin = dp(5);
        content.addView(tagline, taglineParams);

        ProgressBar spinner = new ProgressBar(this);
        LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(dp(32), dp(32));
        spinnerParams.topMargin = dp(26);
        content.addView(spinner, spinnerParams);
        return content;
    }

    private View buildErrorView() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(30), dp(28), dp(30), dp(28));
        content.setBackgroundColor(COFFEE_CREAM);

        TextView heading = new TextView(this);
        heading.setText("Can’t reach Kapeng Barako");
        heading.setTextColor(COFFEE_DARK);
        heading.setTextSize(22);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        content.addView(heading, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        errorMessage = new TextView(this);
        errorMessage.setText("Check your internet connection, then try again.");
        errorMessage.setTextColor(0xFF69564A);
        errorMessage.setTextSize(15);
        errorMessage.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams messageParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        messageParams.topMargin = dp(10);
        content.addView(errorMessage, messageParams);

        Button retry = new Button(this);
        retry.setText("Try again");
        retry.setTextColor(Color.WHITE);
        retry.setBackgroundTintList(android.content.res.ColorStateList.valueOf(COFFEE_DARK));
        retry.setOnClickListener(v -> {
            errorView.setVisibility(View.GONE);
            webView.setVisibility(View.VISIBLE);
            loadingView.setVisibility(View.VISIBLE);
            webView.reload();
        });
        LinearLayout.LayoutParams retryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        retryParams.topMargin = dp(18);
        content.addView(retry, retryParams);
        return content;
    }

    private class ShopWebViewClient extends WebViewClient {
        private final boolean mainView;

        ShopWebViewClient(boolean mainView) { this.mainView = mainView; }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return handleNavigation(view, request.getUrl().toString(), mainView);
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return handleNavigation(view, url, mainView);
        }

        @Override
        public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
            if (mainView) {
                errorView.setVisibility(View.GONE);
                webView.setVisibility(View.VISIBLE);
                if (loadingView != null && webView.getUrl() == null) loadingView.setVisibility(View.VISIBLE);
            }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            if (mainView) {
                if (loadingView != null) loadingView.setVisibility(View.GONE);
                progressBar.setVisibility(View.GONE);
            }
            injectNativePageSupport(view);
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (mainView && request.isForMainFrame()) showLoadError(error.getDescription().toString());
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                        android.webkit.WebResourceResponse response) {
            if (mainView && request.isForMainFrame() && response.getStatusCode() >= 500) {
                showLoadError("The website is temporarily unavailable. Please try again shortly.");
            }
        }

        @Override
        public void onReceivedSslError(WebView view, android.webkit.SslErrorHandler handler,
                                       android.net.http.SslError error) {
            handler.cancel();
            if (mainView) showLoadError("A secure connection could not be established.");
        }
    }

    private boolean handleNavigation(WebView source, String rawUrl, boolean mainView) {
        Uri uri = Uri.parse(rawUrl);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if (("https".equals(scheme) || "http".equals(scheme)) && isTrustedHost(uri.getHost())) {
            return false;
        }
        if ("about".equals(scheme) || "blob".equals(scheme) || "data".equals(scheme)) return false;
        if (mainView) openExternal(uri);
        else if (("https".equals(scheme) || "http".equals(scheme)) && uri.getHost() != null) {
            webView.loadUrl(uri.toString());
            webView.bringToFront();
            source.post(source::destroy);
        } else {
            openExternal(uri);
            source.post(source::destroy);
        }
        return true;
    }

    private void injectNativePageSupport(WebView view) {
        String script = "(function(){try{" +
                "if(window.__kapengNativeReady)return;window.__kapengNativeReady=true;" +
                "var install=document.getElementById('install-app');if(install){install.hidden=true;install.style.display='none';}" +
                "var help=document.getElementById('install-help-dialog');if(help){help.remove();}" +
                "document.querySelectorAll('a[target=\\\"_blank\\\"]').forEach(function(a){a.addEventListener('click',function(e){var u=new URL(a.href,location.href);if(u.origin===location.origin){e.preventDefault();location.href=u.href;}},{once:true});});" +
                "window.print=function(){if(window.KapengBarakoNative&&window.KapengBarakoNative.printPage){window.KapengBarakoNative.printPage();}};" +
                "}catch(e){}})();";
        view.evaluateJavascript(script, null);
    }

    private class ShopChromeClient extends WebChromeClient {
        @Override
        public void onProgressChanged(WebView view, int newProgress) {
            if (view == webView && progressBar != null) {
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                         FileChooserParams params) {
            if (fileChooserCallback != null) fileChooserCallback.onReceiveValue(null);
            fileChooserCallback = callback;
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            picker.addCategory(Intent.CATEGORY_OPENABLE);
            picker.setType("image/*");
            picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                startActivityForResult(picker, FILE_CHOOSER_REQUEST);
                return true;
            } catch (ActivityNotFoundException error) {
                fileChooserCallback = null;
                callback.onReceiveValue(null);
                Toast.makeText(MainActivity.this, "No image picker is available on this device.", Toast.LENGTH_LONG).show();
                return false;
            }
        }

        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture,
                                      Message resultMsg) {
            WebView popup = new WebView(MainActivity.this);
            popupViews.add(popup);
            configureWebView(popup, false);
            popup.setBackgroundColor(Color.WHITE);
            popup.setAlpha(0.01f);
            root.addView(popup, 0, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
            transport.setWebView(popup);
            resultMsg.sendToTarget();
            return true;
        }
    }

    private class NativeBridge {
        private final WebView source;
        NativeBridge(WebView source) { this.source = source; }

        @JavascriptInterface
        public void printPage() {
            runOnUiThread(() -> {
                try {
                    PrintManager manager = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                    String jobName = "Kapeng Barako receipt";
                    manager.print(jobName, source.createPrintDocumentAdapter(jobName),
                            new PrintAttributes.Builder()
                                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                    .setResolution(new PrintAttributes.Resolution("kb", "Kapeng Barako", 300, 300))
                                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                                    .build());
                } catch (Exception error) {
                    Toast.makeText(MainActivity.this, "Printing is not available right now.", Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    private void showLoadError(String description) {
        runOnUiThread(() -> {
            if (loadingView != null) loadingView.setVisibility(View.GONE);
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            webView.setVisibility(View.GONE);
            errorMessage.setText("Check your connection and try again. " + description);
            errorView.setVisibility(View.VISIBLE);
        });
    }

    private boolean isTrustedHost(String host) {
        return SITE_HOST.equalsIgnoreCase(host == null ? "" : host);
    }

    private void openExternal(Uri uri) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException ignored) {
            Toast.makeText(this, "No app is available to open this link.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && fileChooserCallback != null) {
            Uri[] result = null;
            if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
            fileChooserCallback.onReceiveValue(result);
            fileChooserCallback = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onBackPressed() {
        if (errorView != null && errorView.getVisibility() == View.VISIBLE) {
            errorView.setVisibility(View.GONE);
            webView.setVisibility(View.VISIBLE);
            webView.reload();
        } else if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (fileChooserCallback != null) fileChooserCallback.onReceiveValue(null);
        for (WebView popup : popupViews) {
            if (popup != null) {
                popup.stopLoading();
                popup.destroy();
            }
        }
        popupViews.clear();
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        super.onDestroy();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
