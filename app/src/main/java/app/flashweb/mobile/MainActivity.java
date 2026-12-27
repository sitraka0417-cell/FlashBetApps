package app.flashweb.mobile;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ClipData;
import android.net.http.SslError;
import android.webkit.SslErrorHandler;
import androidx.webkit.ScriptHandler;
import androidx.webkit.WebViewCompat;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.webkit.ConsoleMessage;
import android.webkit.WebResourceResponse;
import android.webkit.WebStorage;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;
import java.util.ArrayDeque;
import java.util.Collections;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.provider.MediaStore;
import android.util.Base64;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private static final long PENDING_TTL_MS = 120_000L;
    private static final long WD_TTL_MS = 90_000L;
    // Raha tsy misy code: tsy valide afa-tsy raha mijanona ho hita ny soratra "demande de paiement" tsy misy erreur mandritra izao
    private static final long WD_CONFIRM_MS = 3_000L;

    private WebView webView;
    private SwipeRefreshLayout swipe;
    private ProgressBar progress;
    private View errorView;
    private TextView accountsTab;
    private FrameLayout fullscreenContainer;

    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private ValueCallback<Uri[]> filePathCallback;
    private ActivityResultLauncher<Intent> fileChooserLauncher;

    // Fahazoan-dalana (kamera / micro / toerana)
    private ActivityResultLauncher<String[]> webPermLauncher;
    private ActivityResultLauncher<String[]> geoPermLauncher;
    private PermissionRequest pendingWebRequest;
    private String[] pendingWebResources;
    private String geoOrigin;
    private GeolocationPermissions.Callback geoCallback;

    private ConnectivityManager.NetworkCallback netCallback;

    private boolean loadFailed = false;

    // Compte
    private AccountStore store;
    private SharedPreferences ui;
    private ScriptHandler probeHandler;
    private final ArrayDeque<String> diag = new ArrayDeque<>();
    private String injectJs = "";
    private String flashBase = "";
    private volatile String currentUrl = null;
    private volatile boolean innerScrolled = false;
    private volatile boolean touchAtTop = false;
    private boolean accountsDialogShowing = false;
    private String pendUser = null;
    private String pendPass = null;
    private long pendTime = 0L;
    private volatile long lastLoginAt = 0L;
    private final Set<String> askedReg = new HashSet<>();

    // Retrait miandry fanamafisana
    private String pendWdAmount = null;
    private int pendWdBase = 0;
    private int pendWdErrBase = 0;
    private String pendWdBaseCode = "";
    private volatile long pendWdTime = 0L;
    private long pendWdSeenAt = 0L;
    private final java.util.ArrayDeque<String> wdLog = new java.util.ArrayDeque<>();

    private void logWd(String m) {
        String t = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date());
        wdLog.addLast(t + " " + m);
        while (wdLog.size() > 30) wdLog.removeFirst();
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        flashBase = baseHost(Uri.parse(BuildConfig.START_URL).getHost());
        store = new AccountStore(this);
        ui = getSharedPreferences("ui", MODE_PRIVATE);
        injectJs = loadAsset("fb_inject.js");

        webView = findViewById(R.id.webView);
        swipe = findViewById(R.id.swipe);
        progress = findViewById(R.id.progress);
        errorView = findViewById(R.id.errorView);
        accountsTab = findViewById(R.id.accountsTab);
        fullscreenContainer = findViewById(R.id.fullscreenContainer);

        findViewById(R.id.retryButton).setOnClickListener(v -> retry());

        fileChooserLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (filePathCallback == null) return;
                    Uri[] uris = null;
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        uris = WebChromeClient.FileChooserParams
                                .parseResult(result.getResultCode(), result.getData());
                    }
                    filePathCallback.onReceiveValue(uris);
                    filePathCallback = null;
                });

        webPermLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                    if (pendingWebRequest == null) return;
                    boolean all = !result.containsValue(Boolean.FALSE);
                    if (all) pendingWebRequest.grant(pendingWebResources);
                    else pendingWebRequest.deny();
                    pendingWebRequest = null;
                    pendingWebResources = null;
                });

        geoPermLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                    if (geoCallback == null) return;
                    boolean ok = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                            || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                    geoCallback.invoke(geoOrigin, ok, false);
                    geoCallback = null;
                    geoOrigin = null;
                });

        setupSwipe();
        setupTab();
        setupWebView();
        registerNetworkCallback();

        gateAndStart(savedInstanceState);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (customView != null) {
                    hideCustomView();
                } else if (webView.canGoBack() && !loadFailed) {
                    webView.goBack();
                } else if (loadFailed && webView.canGoBack()) {
                    loadFailed = false;
                    errorView.setVisibility(View.GONE);
                    webView.setVisibility(View.VISIBLE);
                    webView.goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    // ------------------------------------------------------------------ UI

    private void setupSwipe() {
        swipe.setColorSchemeResources(R.color.accent);
        swipe.setDistanceToTriggerSync(Math.round(100 * getResources().getDisplayMetrics().density));
        // Pull-to-refresh: tsy mandray afa-tànana raha tsy nanomboka teo an-tampon'ny efijery ny tsindry,
        // mba tsy hanakana ny scroll / ny bokotra (paramètres, déconnexion) ao amin'ny pejy.
        final float topZone = 90 * getResources().getDisplayMetrics().density;
        webView.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                touchAtTop = ev.getY() <= topZone;
            }
            return false;
        });
        swipe.setOnChildScrollUpCallback((parent, child) ->
                webView.getScrollY() > 0 || innerScrolled || !touchAtTop);
        swipe.setOnRefreshListener(() -> {
            if (loadFailed) {
                retry();
            } else if (!isOnline()) {
                Toast.makeText(this, "Mbola tsy misy internet", Toast.LENGTH_SHORT).show();
                swipe.setRefreshing(false);
            } else {
                webView.reload();
            }
            swipe.postDelayed(() -> swipe.setRefreshing(false), 12000);
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupTab() {
        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        accountsTab.setOnClickListener(v -> showAccounts(false));
        accountsTab.setOnTouchListener(new View.OnTouchListener() {
            private float downY;
            private float startY;
            private boolean moved;
            private boolean longDone;
            private final Runnable longRun = new Runnable() {
                @Override
                public void run() {
                    if (!moved) {
                        longDone = true;
                        showTools();
                    }
                }
            };

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        startY = v.getY();
                        moved = false;
                        longDone = false;
                        v.postDelayed(longRun, 700);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dy = e.getRawY() - downY;
                        if (Math.abs(dy) > slop) {
                            moved = true;
                            v.removeCallbacks(longRun);
                        }
                        if (moved) {
                            ViewGroup parent = (ViewGroup) v.getParent();
                            float max = parent.getHeight() - v.getHeight();
                            v.setY(Math.max(0f, Math.min(max, startY + dy)));
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        v.removeCallbacks(longRun);
                        if (!moved && !longDone) v.performClick();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        v.removeCallbacks(longRun);
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    // ------------------------------------------------------------- WebView

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void setupWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setGeolocationEnabled(true);

        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            // tsy alefa ny header "X-Requested-With: app.flashweb.mobile" (sasany tranonkala manakana izany)
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(s, Collections.<String>emptySet());
        }

        // Fisorohana mba tsy ho "WebView" ny fiheveran'ny tranonkala (Cloudflare, jeux...)
        applyUserAgent();
        applyProbe();
        addDiag("XRW-allowlist supported=" + WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)
                + " docstart=" + WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT));

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(webView, true);

        webView.setBackgroundColor(0xFF000000);
        if (Build.VERSION.SDK_INT >= 26) {
            // tsy hisy "Enregistrer mot de passe dans Google ?" (ny compte manager no mitahiry)
            webView.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        }
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        if (!injectOff()) webView.addJavascriptInterface(new Bridge(), "FlashBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                currentUrl = url;
                addDiag("START " + url);
                store.setActiveVerified(false); // miandry fanamarinana vaovao rehefa vita ny pejy
                loadFailed = false;
                progress.setVisibility(View.VISIBLE);
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                currentUrl = url;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                currentUrl = url;
                addDiag("DONE " + url);
                progress.setVisibility(View.GONE);
                swipe.setRefreshing(false);
                CookieManager.getInstance().flush();
                if (!loadFailed) {
                    errorView.setVisibility(View.GONE);
                    webView.setVisibility(View.VISIBLE);
                }
                if (url != null && isFlashUri(Uri.parse(url)) && !injectJs.isEmpty() && !injectOff()) {
                    view.evaluateJavascript(injectJs, null);
                }
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                String iss = "?", sub = "?";
                try {
                    iss = error.getCertificate().getIssuedBy().getCName() + "/" + error.getCertificate().getIssuedBy().getOName();
                    sub = error.getCertificate().getIssuedTo().getCName();
                } catch (Exception ignored) {
                }
                addDiag("SSL err=" + error.getPrimaryError() + " " + error.getUrl() + " issuer=" + iss + " subject=" + sub);
                handler.cancel(); // tsy ekena ny certificat tsy azo antoka
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                            WebResourceResponse resp) {
                if (resp.getStatusCode() >= 400) {
                    addDiag("HTTP " + resp.getStatusCode() + " " + request.getMethod() + " " + request.getUrl());
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                addDiag("ERR " + error.getDescription() + " " + request.getUrl());
                if (request.isForMainFrame()) {
                    loadFailed = true;
                    swipe.setRefreshing(false);
                    webView.setVisibility(View.INVISIBLE);
                    errorView.setVisibility(View.VISIBLE);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                if (m.message() != null && m.message().startsWith("FBPROBE ")) {
                    addDiag(m.message().substring(8));
                } else if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR
                        || m.messageLevel() == ConsoleMessage.MessageLevel.WARNING) {
                    addDiag("JS " + m.messageLevel() + ": " + m.message() + " @" + m.sourceId() + ":" + m.lineNumber());
                }
                return false;
            }

            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = callback;
                fullscreenContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullscreenContainer.setVisibility(View.VISIBLE);
                setSystemBarsHidden(true);
                setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR);
            }

            @Override
            public void onHideCustomView() {
                hideCustomView();
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                try {
                    fileChooserLauncher.launch(params.createIntent());
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                if (!isFlashUri(request.getOrigin())) {
                    request.deny();
                    return;
                }
                List<String> grantRes = new ArrayList<>();
                List<String> need = new ArrayList<>();
                for (String r : request.getResources()) {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) {
                        grantRes.add(r);
                        if (!has(Manifest.permission.CAMERA)) need.add(Manifest.permission.CAMERA);
                    } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) {
                        grantRes.add(r);
                        if (!has(Manifest.permission.RECORD_AUDIO)) need.add(Manifest.permission.RECORD_AUDIO);
                    } else if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID.equals(r)) {
                        grantRes.add(r);
                    }
                }
                if (grantRes.isEmpty()) {
                    request.deny();
                    return;
                }
                String[] res = grantRes.toArray(new String[0]);
                if (need.isEmpty()) {
                    request.grant(res);
                    return;
                }
                if (pendingWebRequest != null) pendingWebRequest.deny();
                pendingWebRequest = request;
                pendingWebResources = res;
                webPermLauncher.launch(need.toArray(new String[0]));
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest request) {
                if (request == pendingWebRequest) {
                    pendingWebRequest = null;
                    pendingWebResources = null;
                }
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin,
                                                            GeolocationPermissions.Callback callback) {
                if (!isFlashUri(Uri.parse(origin))) {
                    callback.invoke(origin, false, false);
                    return;
                }
                if (has(Manifest.permission.ACCESS_FINE_LOCATION)
                        || has(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                    callback.invoke(origin, true, false);
                    return;
                }
                geoOrigin = origin;
                geoCallback = callback;
                geoPermLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION});
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture,
                                          Message resultMsg) {
                final WebView tmp = new WebView(MainActivity.this);
                tmp.setWebViewClient(new WebViewClient() {
                    private boolean handled = false;

                    private void route(String url) {
                        if (handled || url == null || url.equals("about:blank")) return;
                        handled = true;
                        openFromPopup(Uri.parse(url));
                        tmp.post(tmp::destroy);
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                        route(r.getUrl().toString());
                        return true;
                    }

                    @Override
                    public void onPageStarted(WebView v, String url, Bitmap f) {
                        route(url);
                    }
                });
                WebView.WebViewTransport t = (WebView.WebViewTransport) resultMsg.obj;
                t.setWebView(tmp);
                resultMsg.sendToTarget();
                return true;
            }
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            try {
                if (url.startsWith("blob:")) {
                    String name = URLUtil.guessFileName(url, contentDisposition, mimeType);
                    webView.evaluateJavascript("window.__fbBlob && window.__fbBlob("
                            + JSONObject.quote(url) + "," + JSONObject.quote(name) + ")", null);
                } else if (url.startsWith("data:")) {
                    saveDataUrl(url, mimeType, "");
                } else {
                    DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                    if (mimeType != null) req.setMimeType(mimeType);
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (cookie != null) req.addRequestHeader("Cookie", cookie);
                    if (userAgent != null) req.addRequestHeader("User-Agent", userAgent);
                    String fn = URLUtil.guessFileName(url, contentDisposition, mimeType);
                    req.setTitle(fn);
                    req.setNotificationVisibility(
                            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    if (Build.VERSION.SDK_INT >= 29) {
                        req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fn);
                    } else {
                        req.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, fn);
                    }
                    DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    dm.enqueue(req);
                    Toast.makeText(this, "Mikarika: " + fn, Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                }
            }
        });
    }

    /** true = efa voakarakara eto (tsy atao ao anaty WebView). */
    private boolean handleUrl(Uri uri) {
        String scheme = uri.getScheme();
        if (scheme == null) return false;
        scheme = scheme.toLowerCase(Locale.ROOT);

        if (scheme.equals("http") || scheme.equals("https") || scheme.equals("about")
                || scheme.equals("blob") || scheme.equals("data") || scheme.equals("javascript")) {
            return false;
        }

        try {
            if (scheme.equals("intent")) {
                Intent intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
                intent.addCategory(Intent.CATEGORY_BROWSABLE);
                intent.setComponent(null);
                intent.setSelector(null);
                try {
                    startActivity(intent);
                } catch (ActivityNotFoundException e) {
                    String fallback = intent.getStringExtra("browser_fallback_url");
                    if (fallback != null) webView.loadUrl(fallback);
                }
            } else {
                // tel:, mailto:, whatsapp:, market: ...
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            }
        } catch (ActivityNotFoundException | URISyntaxException | SecurityException ignored) {
        }
        return true;
    }

    /** Fikandrana (window.open / target=_blank): flashbet = ato ; hafa = navigateur. */
    private void openFromPopup(Uri uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (scheme.equals("http") || scheme.equals("https")) {
            if (isFlashUri(uri)) {
                webView.loadUrl(uri.toString());
            } else {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (ActivityNotFoundException ignored) {
                }
            }
        } else {
            handleUrl(uri);
        }
    }

    private void retry() {
        if (!isOnline()) {
            Toast.makeText(this, "Mbola tsy misy internet", Toast.LENGTH_SHORT).show();
            swipe.setRefreshing(false);
            return;
        }
        loadFailed = false;
        errorView.setVisibility(View.GONE);
        webView.setVisibility(View.VISIBLE);
        String url = webView.getUrl();
        if (url == null || url.isEmpty() || url.startsWith("about:")) {
            webView.loadUrl(BuildConfig.START_URL);
        } else {
            webView.reload();
        }
    }

    // ------------------------------------------------------------ Réseau

    private boolean isOnline() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (Build.VERSION.SDK_INT >= 23) {
                Network n = cm.getActiveNetwork();
                if (n == null) return false;
                NetworkCapabilities c = cm.getNetworkCapabilities(n);
                return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            }
            android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Throwable e) {
            return true;
        }
    }

    private void registerNetworkCallback() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            netCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    runOnUiThread(() -> {
                        if (loadFailed) retry();
                    });
                }
            };
            if (Build.VERSION.SDK_INT >= 24) {
                cm.registerDefaultNetworkCallback(netCallback);
            } else {
                cm.registerNetworkCallback(new android.net.NetworkRequest.Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), netCallback);
            }
        } catch (Throwable e) {
            netCallback = null;
        }
    }

    // ------------------------------------------------------------- Compte

    private static String baseHost(String host) {
        if (host == null) return "";
        String h = host.toLowerCase(Locale.ROOT);
        String[] p = h.split("\\.");
        if (p.length <= 2) return h;
        return p[p.length - 2] + "." + p[p.length - 1];
    }

    private boolean isFlashUri(Uri u) {
        return u != null && "https".equalsIgnoreCase(u.getScheme())
                && !flashBase.isEmpty() && flashBase.equals(baseHost(u.getHost()));
    }

    private boolean isFlashPage() {
        String u = currentUrl;
        return u != null && isFlashUri(Uri.parse(u));
    }

    private void showAccounts(final boolean popup) {
        if (accountsDialogShowing || isFinishing()) return;
        accountsDialogShowing = true;
        AccountsUi.showList(this, store,
                popup ? "Safidio ny compte" : "Ireo compte",
                popup,
                this::pickAccount,
                () -> accountsDialogShowing = false);
    }

    private void pickAccount(final AccountStore.Account a) {
        if (a == null) return;
        if (!isFlashPage()) {
            Toast.makeText(this, "Tsy eo amin'ny pejy login ianao", Toast.LENGTH_SHORT).show();
            return;
        }
        String js = "window.__fbFill ? window.__fbFill(" + JSONObject.quote(a.phone) + ","
                + JSONObject.quote(a.pass) + ",true) : false";
        webView.evaluateJavascript(js, value -> {
            if ("true".equals(value)) {
                pendUser = a.phone;
                pendPass = a.pass;
                pendTime = System.currentTimeMillis();
                Toast.makeText(this, "Miditra: " + a.phone, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Tsy hita ny saha fidirana (login) ao amin'ny pejy", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void handleFormState(boolean hasPwd) {
        if (pendUser == null) return;
        if (System.currentTimeMillis() - pendTime > PENDING_TTL_MS) {
            pendUser = null;
            pendPass = null;
            return;
        }
        if (hasPwd) return; // mbola ao amin'ny pejy login (mety diso ny fidirana)
        String u = pendUser;
        String p = pendPass;
        pendUser = null;
        pendPass = null;
        onLoginSuccess(u, p);
    }

    private void onLoginSuccess(final String u, final String p) {
        final AccountStore.Account a = store.find(u);
        store.setActiveId(a != null ? a.id : null);
        store.setActiveVerified(a != null);
        lastLoginAt = System.currentTimeMillis();
        if (a != null) {
            int n = store.increment(a.id);
            Toast.makeText(this, a.phone + " \u2022 niditra impiro androany: " + n, Toast.LENGTH_SHORT).show();
            if (!a.pass.equals(p)) {
                AccountsUi.confirm(this, "Mot de passe vaovao",
                        "Ovaina ve ny mot de passe voatahiry ho an'ny " + a.phone + "?", () -> {
                            a.pass = p;
                            store.upsert(a);
                            Toast.makeText(this, "Voaova ny mot de passe", Toast.LENGTH_SHORT).show();
                        });
            }
        } else {
            if (askedReg.contains(AccountStore.normKey(u))) return; // efa nanontaniana tamin'ny inscription
            AccountsUi.confirm(this, "Compte vaovao",
                    "Tahirizina ve ny compte " + u + "?", () -> {
                        AccountStore.Account na = new AccountStore.Account();
                        na.grp = store.getLastGroup();
                        na.phone = u;
                        na.pass = p;
                        store.upsert(na);
                        store.increment(na.id);
                        store.setActiveId(na.id);
                        store.setActiveVerified(true);
                        lastLoginAt = System.currentTimeMillis();
                        Toast.makeText(this, "Voatahiry ny compte", Toast.LENGTH_SHORT).show();
                    });
        }
    }

    // ------------------------------------------------------------ Fitaovana / diagnostic

    private boolean uaDefault() {
        return ui.getBoolean("ua_default", false);
    }

    private boolean injectOff() {
        return ui.getBoolean("inject_off", false);
    }

    private void applyUserAgent() {
        WebSettings st = webView.getSettings();
        st.setUserAgentString(null); // averina ny UA mahazatra
        if (!uaDefault()) {
            String ua = st.getUserAgentString();
            ua = ua.replace("; wv", "").replaceAll("Version/\\d+\\.\\d+ ", "");
            st.setUserAgentString(ua);
        }
    }

    private boolean probeOn() {
        return ui.getBoolean("probe", true);
    }

    private void applyProbe() {
        if (probeHandler != null) {
            probeHandler.remove();
            probeHandler = null;
        }
        if (!probeOn()) return;
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return;
        String js = loadAsset("fb_probe.js");
        if (js.isEmpty()) return;
        Uri u = Uri.parse(BuildConfig.START_URL);
        probeHandler = WebViewCompat.addDocumentStartJavaScript(webView, js,
                Collections.singleton(u.getScheme() + "://" + u.getHost()));
    }

    private void addDiag(String line) {
        synchronized (diag) {
            diag.addLast(line.length() > 300 ? line.substring(0, 300) : line);
            while (diag.size() > 150) diag.removeFirst();
        }
    }

    private void reloadHard() {
        loadFailed = false;
        errorView.setVisibility(View.GONE);
        webView.setVisibility(View.VISIBLE);
        webView.loadUrl(BuildConfig.START_URL);
    }

    /** Tsindrio ela ny tab \uD83D\uDC64 hanokatra ity menio ity (mandeha na dia tsy mivoha aza ny pejy). */
    private void showTools() {
        final String[] items = {
                "\u21BB Averina ny pejy",
                "\uD83E\uDDF9 Fafana ny cache",
                "\uD83D\uDDD1 Fafana ny data an'ny site (miala amin'ny site)",
                "\uD83D\uDC64 User-Agent: " + (uaDefault() ? "mahazatra (WebView)" : "novaina (Chrome)") + " \u2192 ovay",
                "\uD83E\uDDE9 Injection compte/retrait: " + (injectOff() ? "TSY MANDEHA" : "mandeha") + " \u2192 ovay",
                "\uD83D\uDD2C Probe (mitady erreur): " + (probeOn() ? "mandeha" : "tsy mandeha") + " \u2192 ovay",
                "\uD83D\uDCCB Diagnostic (copier)",
                "\uD83C\uDF10 Sokafy amin'ny navigateur"
        };
        new AlertDialog.Builder(this)
                .setTitle("Fitaovana")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            reloadHard();
                            break;
                        case 1:
                            webView.clearCache(true);
                            Toast.makeText(this, "Voafafa ny cache", Toast.LENGTH_SHORT).show();
                            reloadHard();
                            break;
                        case 2:
                            webView.clearCache(true);
                            WebStorage.getInstance().deleteAllData();
                            CookieManager.getInstance().removeAllCookies(null);
                            CookieManager.getInstance().flush();
                            Toast.makeText(this, "Voafafa ny data an'ny site", Toast.LENGTH_SHORT).show();
                            reloadHard();
                            break;
                        case 3:
                            ui.edit().putBoolean("ua_default", !uaDefault()).apply();
                            applyUserAgent();
                            Toast.makeText(this, uaDefault() ? "User-Agent mahazatra" : "User-Agent novaina",
                                    Toast.LENGTH_SHORT).show();
                            reloadHard();
                            break;
                        case 4:
                            ui.edit().putBoolean("inject_off", !injectOff()).apply();
                            if (injectOff()) webView.removeJavascriptInterface("FlashBridge");
                            else webView.addJavascriptInterface(new Bridge(), "FlashBridge");
                            Toast.makeText(this, injectOff() ? "Injection: tsy mandeha" : "Injection: mandeha",
                                    Toast.LENGTH_SHORT).show();
                            reloadHard();
                            break;
                        case 5:
                            ui.edit().putBoolean("probe", !probeOn()).apply();
                            applyProbe();
                            Toast.makeText(this, probeOn() ? "Probe: mandeha" : "Probe: tsy mandeha",
                                    Toast.LENGTH_SHORT).show();
                            reloadHard();
                            break;
                        case 6:
                            showDiag();
                            break;
                        default:
                            try {
                                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.START_URL)));
                            } catch (Exception ignored) {
                            }
                    }
                })
                .setNegativeButton("Akatona", null)
                .show();
    }

    private void showDiag() {
        StringBuilder sb = new StringBuilder();
        sb.append("App ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
        sb.append("Android ").append(Build.VERSION.RELEASE).append(" API ").append(Build.VERSION.SDK_INT).append("\n");
        if (Build.VERSION.SDK_INT >= 26) {
            PackageInfo pi = WebView.getCurrentWebViewPackage();
            if (pi != null) sb.append("WebView ").append(pi.versionName).append("\n");
        }
        sb.append("ua_default=").append(uaDefault()).append(" inject_off=").append(injectOff()).append(" probe=").append(probeOn()).append("\n");
        sb.append("url=").append(webView.getUrl()).append("\n");
        sb.append("UA=").append(webView.getSettings().getUserAgentString()).append("\n\n");
        synchronized (diag) {
            for (String l : diag) sb.append(l).append('\n');
            if (diag.isEmpty()) sb.append("(tsy misy erreur voarakitra)\n");
        }
        final String text = sb.toString();
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setPadding(40, 20, 40, 20);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle("Diagnostic")
                .setView(sv)
                .setPositiveButton("Copier", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("FlashBet diagnostic", text));
                    Toast.makeText(this, "Voakopia", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Akatona", null)
                .show();
    }

    // ------------------------------------------------------------ Clé d'accès

    private void gateAndStart(final Bundle saved) {
        if (!KeyGate.enabled(this) || store.isActivated(KeyGate.deviceHash(this))) {
            startLoading(saved);
            return;
        }
        swipe.setVisibility(View.INVISIBLE);
        accountsTab.setVisibility(View.GONE);
        showGate(saved);
    }

    private void startLoading(Bundle saved) {
        swipe.setVisibility(View.VISIBLE);
        accountsTab.setVisibility(View.VISIBLE);
        if (saved == null || webView.restoreState(saved) == null) {
            webView.loadUrl(BuildConfig.START_URL);
        }
    }

    private void showGate(final Bundle saved) {
        final EditText in = new EditText(this);
        in.setHint("XXXX-XXXX-XXXX");
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        final TextView msg = new TextView(this);
        msg.setTextSize(13);
        msg.setPadding(0, 12, 0, 0);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(60, 10, 60, 0);
        box.addView(in);
        box.addView(msg);
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("Clé d'accès")
                .setMessage("Soraty ny clé d'accès nomena anao hampiasana ny app.")
                .setView(box)
                .setCancelable(false)
                .setPositiveButton("Alefa", null)
                .setNegativeButton("Hiala", (x, w) -> finish())
                .create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(y -> {
            final Button b = d.getButton(AlertDialog.BUTTON_POSITIVE);
            final String key = in.getText().toString();
            b.setEnabled(false);
            msg.setTextColor(0xFF9E9E9E);
            msg.setText("Mamarina...");
            final android.content.Context app = getApplicationContext();
            new Thread(() -> {
                final int id = KeyGate.keyId(app, key);
                final int r = KeyGate.activate(app, key);
                runOnUiThread(() -> {
                    if (r == KeyGate.OK) {
                        store.setActivated(id, KeyGate.deviceHash(this));
                        d.dismiss();
                        startLoading(saved);
                        return;
                    }
                    String m;
                    if (r == KeyGate.INVALID) m = "Clé tsy marina.";
                    else if (r == KeyGate.USED_ELSEWHERE) m = "Efa nampiasaina tamin'ny appareil hafa ity clé ity.";
                    else if (r == KeyGate.NO_NETWORK) m = "Mila internet hanamarinana ny clé.";
                    else m = "Tsy afaka nanamarina (hadisoana). Andramo indray.";
                    msg.setTextColor(0xFFFF8A80);
                    msg.setText(m);
                    b.setEnabled(true);
                });
            }).start();
        }));
        d.show();
    }

    // ------------------------------------------------------------- Retrait

    /** Mampiseho ny saha hita ao amin'ny pejy (ho an'ny fanitsiana); azo adika ary alefa. */
    void showDiagnostic() {
        webView.evaluateJavascript("window.__fbDump ? window.__fbDump() : 'tsy misy (JS taloha)'", raw -> {
            String txt;
            try {
                txt = String.valueOf(new org.json.JSONTokener(raw).nextValue());
            } catch (Exception e) {
                txt = String.valueOf(raw);
            }
            txt = txt + "\n--- JAVA LOG ---\n" + android.text.TextUtils.join("\n", wdLog);
            final String text = txt;
            int pad = Math.round(14 * getResources().getDisplayMetrics().density);
            TextView tv = new TextView(this);
            tv.setText(text);
            tv.setTextIsSelectable(true);
            tv.setTextSize(11);
            tv.setTypeface(android.graphics.Typeface.MONOSPACE);
            tv.setPadding(pad, pad, pad, pad);
            android.widget.ScrollView sv = new android.widget.ScrollView(this);
            sv.addView(tv);
            new AlertDialog.Builder(this)
                    .setTitle("Diagnostic pejy")
                    .setView(sv)
                    .setPositiveButton("Adikao", (d, w) -> {
                        android.content.ClipboardManager cm =
                                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("diagnostic", text));
                            Toast.makeText(this, "Voadika", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Akatona", null)
                    .show();
        });
    }

    private void clearWd() {
        pendWdAmount = null;
        pendWdTime = 0L;
        pendWdSeenAt = 0L;
    }

    private void handleWd(int count, int err, String code) {
        if (pendWdAmount == null) return;
        if (System.currentTimeMillis() - pendWdTime > WD_TTL_MS) {
            logWd("TTL: nofafana ny miandry (" + pendWdAmount + ")");
            clearWd();
            return;
        }
        if (err > pendWdErrBase) { // misy erreur vaovao: tsy valide
            logWd("ERREUR: tsy voarakitra (" + pendWdAmount + ")");
            clearWd();
            return;
        }
        boolean newCode = code != null && !code.isEmpty() && !code.equals(pendWdBaseCode);
        boolean confirmed = newCode; // code transaction vaovao = voamarina tanteraka
        if (!confirmed) {
            if (count > pendWdBase) {
                // soratra "en cours de traitement" / "demande de paiement": mety ho miandry fotsiny (loading) dia misy erreur aorian'izay
                long now = System.currentTimeMillis();
                if (pendWdSeenAt == 0L) {
                    pendWdSeenAt = now;
                    return;
                }
                confirmed = now - pendWdSeenAt >= WD_CONFIRM_MS;
            } else {
                pendWdSeenAt = 0L; // nanjavona ny soratra: mbola tsy vita
            }
        }
        if (confirmed) {
            String s = pendWdAmount;
            logWd("VALIDE amt=" + s + (newCode ? " code=" + code : " (tsy misy code)"));
            clearWd();
            try {
                long amt = Math.round(Double.parseDouble(s));
                if (amt > 0) recordWithdrawal(amt, newCode ? code : "");
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private void recordWithdrawal(final long amount, final String code) {
        if (store.hasCode(code)) return; // efa voatahiry io code io
        AccountStore.Account a = store.findById(store.getActiveId());
        if (a != null) {
            boolean rep = store.addWithdrawal(a, amount, code);
            Toast.makeText(this, "Retrait " + AccountStore.formatAr(amount) + " \u2022 " + a.phone
                    + (rep ? " (nosoloina ny retrait tsy nahomby teo aloha)" : ""),
                    Toast.LENGTH_LONG).show();
            return;
        }
        final List<AccountStore.Account> list = store.list();
        if (list.isEmpty()) {
            store.addWithdrawal(null, amount, code);
            Toast.makeText(this, "Retrait " + AccountStore.formatAr(amount) + " voatahiry", Toast.LENGTH_LONG).show();
            return;
        }
        String[] items = new String[list.size()];
        for (int i = 0; i < items.length; i++) items[i] = store.labelOf(list.get(i)) + ". " + list.get(i).phone;
        new AlertDialog.Builder(this)
                .setTitle("Retrait " + AccountStore.formatAr(amount) + " : compte iza?")
                .setCancelable(false)
                .setItems(items, (d, which) -> {
                    AccountStore.Account sel = list.get(which);
                    store.setActiveId(sel.id);
                    boolean rep = store.addWithdrawal(sel, amount, code);
                    Toast.makeText(this, "Retrait " + AccountStore.formatAr(amount) + " \u2022 " + sel.phone
                            + (rep ? " (nosoloina ny retrait tsy nahomby teo aloha)" : ""),
                            Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Tsy fantatra", (d, w) -> store.addWithdrawal(null, amount, code))
                .show();
    }

    /** Inscription: rehefa alefa ny formulaire, manontany raha ampidirina ao amin'ny lisitra. */
    private void handleRegSubmit(final String u, final String p) {
        pendUser = u;
        pendPass = p;
        pendTime = System.currentTimeMillis();
        if (store.find(u) != null) return;
        String key = AccountStore.normKey(u);
        if (askedReg.contains(key)) return;
        askedReg.add(key);
        AccountsUi.confirm(this, "Compte vaovao",
                "Ampidirina ve ao amin'ny lisitry ny compte ny " + u + " ?\n\n"
                        + "Ho voamarika fa efa nidirana rehefa tafiditra tanteraka (aorian'ny code de confirmation).",
                () -> {
                    AccountStore.Account na = new AccountStore.Account();
                    na.grp = store.getLastGroup();
                    na.phone = u;
                    na.pass = p;
                    store.upsert(na);
                    Toast.makeText(this, "Voatahiry ny compte " + store.labelOf(na), Toast.LENGTH_SHORT).show();
                });
    }

    /** Tetezana JS -> Java. Tsy mamerina tenimiafina na oviana na oviana. */
    public final class Bridge {
        @JavascriptInterface
        public void loginFormShown() {
            runOnUiThread(() -> {
                if (isFlashPage()) {
                    store.setActiveId(null); // misy pejy login = tsy miditra intsony
                    store.setActiveVerified(false);
                    showAccounts(true);
                }
            });
        }

        @JavascriptInterface
        public void typed(final String u, final String p) {
            if (u == null || p == null) return;
            runOnUiThread(() -> {
                if (isFlashPage()) {
                    pendUser = u;
                    pendPass = p;
                    pendTime = System.currentTimeMillis();
                }
            });
        }

        @JavascriptInterface
        public void formState(final boolean hasPwd) {
            runOnUiThread(() -> {
                if (!isFlashPage()) return;
                handleFormState(hasPwd);
            });
        }

        @JavascriptInterface
        public void wdSubmit(final String amount, final int base, final int errBase, final String baseCode) {
            runOnUiThread(() -> {
                if (!isFlashPage()) return;
                pendWdAmount = amount;
                pendWdBase = base;
                pendWdErrBase = errBase;
                pendWdBaseCode = baseCode == null ? "" : baseCode;
                pendWdSeenAt = 0L;
                logWd("submit amt=" + amount + " base=" + base + " err=" + errBase + " code0=" + pendWdBaseCode);
                pendWdTime = System.currentTimeMillis();
            });
        }

        /** Rehefa voasoratra ny montant: ny app no mameno ny mot de passe an'ny compte miditra (tsy mamerina azy any amin'ny JS). */
        @JavascriptInterface
        public void wdPwdWanted() {
            runOnUiThread(() -> {
                if (!isFlashPage()) return;
                AccountStore.Account a = store.findById(store.getActiveId());
                if (a == null || a.pass == null || a.pass.isEmpty()) return;
                webView.evaluateJavascript("window.__fbSetPwd ? window.__fbSetPwd("
                        + JSONObject.quote(a.pass) + ") : false", null);
            });
        }

        @JavascriptInterface
        public boolean wdPending() {
            long t = pendWdTime;
            return t > 0 && System.currentTimeMillis() - t <= WD_TTL_MS;
        }

        @JavascriptInterface
        public void wdState(final int count, final int err, final String code) {
            runOnUiThread(() -> {
                if (isFlashPage()) handleWd(count, err, code);
            });
        }

        @JavascriptInterface
        public void regSubmit(final String u, final String p) {
            if (u == null || p == null) return;
            runOnUiThread(() -> {
                if (isFlashPage()) handleRegSubmit(u, p);
            });
        }

        @JavascriptInterface
        public void awaitingCode() {
            runOnUiThread(() -> {
                if (isFlashPage() && pendUser != null) pendTime = System.currentTimeMillis();
            });
        }

        /** loggedOut = mbola hita ny bokotra "Connexion"/"Inscription" => tsy mbola tafiditra. */
        @JavascriptInterface
        public void authState(final boolean loggedOut) {
            runOnUiThread(() -> {
                if (!isFlashPage()) return;
                if (loggedOut) {
                    // mbola vao tafiditra ve? avelao kely ny pejy hanavao ny header
                    if (System.currentTimeMillis() - lastLoginAt < 8000) return;
                    store.setActiveId(null);
                    store.setActiveVerified(false);
                } else {
                    store.setActiveVerified(store.getActiveId() != null);
                }
            });
        }

        @JavascriptInterface
        public void innerScrolled(boolean b) {
            innerScrolled = b;
        }

        @JavascriptInterface
        public void saveBlob(String dataUrl, String mime, String name) {
            if (isFlashPage()) saveDataUrl(dataUrl, mime, name);
        }
    }

    // ------------------------------------------------------------ Fisintonana

    private void saveDataUrl(String dataUrl, String mime, String name) {
        try {
            int comma = dataUrl.indexOf(',');
            if (comma < 0) return;
            String header = dataUrl.substring(0, comma);
            String data = dataUrl.substring(comma + 1);
            String type = mime;
            if ((type == null || type.isEmpty()) && header.startsWith("data:")) {
                int semi = header.indexOf(';');
                type = header.substring(5, semi > 0 ? semi : header.length());
            }
            if (type == null || type.isEmpty()) type = "application/octet-stream";
            byte[] bytes = header.contains(";base64")
                    ? Base64.decode(data, Base64.DEFAULT)
                    : Uri.decode(data).getBytes("UTF-8");

            String fn = name;
            if (fn == null || fn.isEmpty()) {
                String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(type);
                fn = "FlashBet_" + System.currentTimeMillis() + (ext != null ? "." + ext : "");
            }

            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, fn);
                cv.put(MediaStore.Downloads.MIME_TYPE, type);
                cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri out = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (out == null) return;
                try (OutputStream os = getContentResolver().openOutputStream(out)) {
                    if (os != null) os.write(bytes);
                }
            } else {
                File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (dir == null) return;
                try (FileOutputStream os = new FileOutputStream(new File(dir, fn))) {
                    os.write(bytes);
                }
            }
            final String shown = fn;
            runOnUiThread(() -> Toast.makeText(this, "Voatahiry ao amin'ny Downloads: " + shown,
                    Toast.LENGTH_LONG).show());
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, "Tsy afaka nitahiry ny rakitra", Toast.LENGTH_SHORT).show());
        }
    }

    // -------------------------------------------------------------- Hafa

    private boolean has(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private String loadAsset(String name) {
        try (InputStream in = getAssets().open(name);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (IOException e) {
            return "";
        }
    }

    private void hideCustomView() {
        if (customView == null) return;
        fullscreenContainer.removeView(customView);
        fullscreenContainer.setVisibility(View.GONE);
        customView = null;
        if (customViewCallback != null) {
            customViewCallback.onCustomViewHidden();
            customViewCallback = null;
        }
        setSystemBarsHidden(false);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    }

    private void setSystemBarsHidden(boolean hidden) {
        WindowInsetsControllerCompat c =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (hidden) {
            c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.hide(WindowInsetsCompat.Type.systemBars());
        } else {
            c.show(WindowInsetsCompat.Type.systemBars());
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        webView.saveState(outState);
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
        webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        webView.onResume();
    }

    @Override
    protected void onDestroy() {
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }
        if (netCallback != null) {
            try {
                ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE))
                        .unregisterNetworkCallback(netCallback);
            } catch (Exception ignored) {
            }
            netCallback = null;
        }
        webView.destroy();
        super.onDestroy();
    }
}
