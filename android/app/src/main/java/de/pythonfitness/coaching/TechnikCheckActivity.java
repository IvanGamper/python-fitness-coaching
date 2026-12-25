package de.pythonfitness.coaching;

import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.pm.ApplicationInfo;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

public final class TechnikCheckActivity extends ComponentActivity {
    private static final String SITE = "pythonfitness.de";
    private static final String CHECK_PATH = "/coaching/technik-check/";
    private static final String HANDSTAND_PATH = "/code/technikcheck/";
    private static final String CHECK_URL = "https://" + SITE + CHECK_PATH;

    private WebView webView;
    private View loadError;
    private ValueCallback<Uri[]> pendingFile;
    private String requestedMimeType;

    private final ActivityResultLauncher<String[]> pickDocument =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onDocumentPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_technik_check);

        View root = findViewById(R.id.technik_check_screen);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, windowInsets) -> {
                Insets insets = windowInsets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
                return WindowInsets.CONSUMED;
            });
        }

        webView = findViewById(R.id.technik_check_web);
        loadError = findViewById(R.id.technik_check_error);
        findViewById(R.id.technik_check_back).setOnClickListener(view -> finish());
        loadError.setOnClickListener(view -> loadCheck());

        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true);
        }

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (!"https".equals(uri.getScheme()) || !SITE.equals(uri.getHost())
                        || uri.getUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) {
                    return true;
                }

                String path = uri.getPath();
                if (request.isForMainFrame()) {
                    if ("/coaching/".equals(path) && "angebote".equals(uri.getFragment())) {
                        finish();
                    }
                    return !CHECK_PATH.equals(path);
                }

                return !HANDSTAND_PATH.equals(path);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    showLoadError();
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                            WebResourceResponse errorResponse) {
                if (request.isForMainFrame()) {
                    showLoadError();
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                String[] types = params.getAcceptTypes();
                String type = types.length == 1 ? types[0] : "";
                if (pendingFile != null || params.getMode() != FileChooserParams.MODE_OPEN
                        || params.isCaptureEnabled()
                        || !("image/*".equals(type) || "video/*".equals(type))) {
                    callback.onReceiveValue(null);
                    return true;
                }

                pendingFile = callback;
                requestedMimeType = type;
                try {
                    pickDocument.launch(new String[]{type});
                } catch (ActivityNotFoundException error) {
                    finishFileRequest(null);
                }
                return true;
            }
        });

        loadCheck();
    }

    private void loadCheck() {
        loadError.setVisibility(View.GONE);
        webView.setVisibility(View.VISIBLE);
        webView.loadUrl(CHECK_URL);
    }

    private void showLoadError() {
        webView.setVisibility(View.GONE);
        loadError.setVisibility(View.VISIBLE);
    }

    private void onDocumentPicked(Uri uri) {
        if (pendingFile == null) {
            return;
        }
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            finishFileRequest(null);
            return;
        }

        String mimeType = getContentResolver().getType(uri);
        String mediaPrefix = requestedMimeType.substring(0, requestedMimeType.length() - 1);
        finishFileRequest(mimeType != null && mimeType.startsWith(mediaPrefix) ? uri : null);
    }

    private void finishFileRequest(Uri uri) {
        ValueCallback<Uri[]> callback = pendingFile;
        pendingFile = null;
        requestedMimeType = null;
        if (callback != null) {
            callback.onReceiveValue(uri == null ? null : new Uri[]{uri});
        }
    }

    @Override
    protected void onDestroy() {
        finishFileRequest(null);
        ((ViewGroup) webView.getParent()).removeView(webView);
        webView.destroy();
        super.onDestroy();
    }
}
