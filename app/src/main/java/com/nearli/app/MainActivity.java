package com.nearli.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class MainActivity extends Activity {
    static int BG,PANEL,SURFACE,LINE,TEXT,MUTED,ACCENT,TEAL,GREEN,RED,AMBER,ON_ACCENT,SOFT;
    static final double HOME_LAT=35.1, HOME_LNG=38.5;
    static final int MATCH=-1, WRAP=-2;
    private Api api;
    private ScrollView scroll;
    private LinearLayout root, nearbyChips, emptyResults, nav, mapPreview, mapStatus;
    private TextView resultTitle, connection, pickText;
    private FrameLayout mapFrame, pages;
    private LinearLayout nearbyPage;
    private ScrollView settingsPage;
    private ListView resultList;
    private BaseAdapter resultAdapter;
    private List<Place> shownResults=new ArrayList<>();
    private TextView searchArea;
    private ExploreSheet exploreSheet;
    private final List<View> browseOverlays=new ArrayList<>();
    private int page=0;
    private LinearLayout pickBanner;
    private NearliMap map;
    private RouteSource routes;
    private LinearLayout routePanel,guidanceBanner;
    private Place routeTarget,pendingRoute;
    private boolean routeWalking,pendingWalking;
    private RouteSource.Result routeResult;
    private RouteProgress routeProgress;
    private RouteProgress.Snapshot guidanceSnapshot;
    private boolean guiding,following,routeConsent;
    private long lastGuidanceUpdate;
    private EditText search;
    private List<Place> ownerPlaces=new ArrayList<>(), osmPlaces=new ArrayList<>();
    private PlacesSource placesSource;
    private String placeError;
    private boolean placesLoading=false,cameraTouched=false,hasLocation=false,locationUnavailable=false,awaitingPrecise=false,locationCentered=false,consentPrompted=false,consentOpen=false;
    private double userLat,userLng;
    private MapBounds queryBounds;
    private int queryCategory=-1,previousPage=-1,ownerRequest=0;
    private double previewId=Double.NaN;
    private String previewKey="";
    private double expandedPlaceId=Double.NaN;
    private LocationListener activeLocation;
    private LocationListener trackingLocation;
    private boolean resumed;
    private Location latestLocation;
    private Runnable locationTimeout;
    private int category=-1;
    private Place selected;
    private boolean connected=false, picking=false, locationForShop=false;
    private double originLat=HOME_LAT, originLng=HOME_LNG;
    private JSONObject draft;
    private final Handler handler=new Handler();
    private final Runnable refreshTask=new Runnable(){public void run(){refresh();handler.postDelayed(this,60000);}};
    private final Runnable autoSearch=()->{
        if(resumed&&page==0&&!picking&&routeTarget==null&&map!=null&&map.localZoom()&&!currentQuery())loadPlaces();
    };

    @Override protected void attachBaseContext(Context base){
        String lang=base.getSharedPreferences("nearli",MODE_PRIVATE).getString("language",
            Locale.getDefault().getLanguage().equals("ar")?"ar":"en");
        Words.arabic=lang.equals("ar");
        Configuration config=new Configuration(base.getResources().getConfiguration());
        Locale locale=Locale.forLanguageTag(Words.arabic?"ar-SY":"en");
        config.setLocale(locale);config.setLayoutDirection(locale);
        super.attachBaseContext(base.createConfigurationContext(config));
    }
    String tr(String s){return Words.t(s);}
    void enter(View v,long delay){
        if(!ValueAnimator.areAnimatorsEnabled() || getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("reduceMotion",false))return;
        v.animate().cancel();v.setAlpha(0);v.setTranslationY(dp(8));
        v.animate().alpha(1).translationY(0).setStartDelay(delay).setDuration(240)
            .setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
    }
    void languagePicker(){
        new AlertDialog.Builder(this).setTitle(tr("Language"))
            .setSingleChoiceItems(new String[]{"English","العربية"},Words.arabic?1:0,(d,which)->{
                String next=which==1?"ar":"en";
                getSharedPreferences("nearli",MODE_PRIVATE).edit().putString("language",next).apply();
                d.dismiss();if((which==1)!=Words.arabic)recreate();
            }).setNegativeButton(tr("Cancel"),null).show();
    }

    @Override public void onCreate(Bundle state) {
        ThemePalette.initializeDaylight(this);
        boolean dark=ThemePalette.dark(this);
        setTheme(dark?R.style.AppThemeDark:R.style.AppTheme);
        ThemePalette.apply(this);
        int accentStyle=getResources().getIdentifier("Accent"+(dark?"Dark":"Light")+ThemePalette.index(this),"style",getPackageName());
        if(accentStyle!=0)getTheme().applyStyle(accentStyle,true);
        super.onCreate(state);colorsExpanded=state!=null&&state.getBoolean("colorsExpanded",false);
        api=new Api(this);placesSource=new PlacesSource(this);routes=new RouteSource(this);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(SURFACE);
        int flags=getWindow().getDecorView().getSystemUiVisibility();
        if(dark)flags&=~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        else flags|=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
        loadLocalShop();buildScreen(); render(); refresh();
        if(state!=null&&state.getInt("page",0)==2)showPage(2);
        if(hasLocationPermission())locate(true);
        else if(!getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("locationIntroShown",false))
            handler.post(this::locationIntro);
        if(api.signedIn()&&!getSharedPreferences("nearli",MODE_PRIVATE).contains("remindersEnabled"))
            ReminderReceiver.enable(this);
        if(api.signedIn()||localOwner()) ReminderReceiver.schedule(this);
        if(getIntent().getBooleanExtra("owner",false)) handler.postDelayed(this::ownerEntry,500);
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putInt("page",page);state.putBoolean("colorsExpanded",colorsExpanded);super.onSaveInstanceState(state);
    }
    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent); setIntent(intent);
        if(intent.getBooleanExtra("owner",false)) ownerEntry();
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;handler.postDelayed(refreshTask,60000);
        if(!hasLocationPermission()&&hasLocation){
            hasLocation=false;latestLocation=null;if(map!=null)map.clearUserLocation();
            clearRoute();render();
        }
        if(map!=null&&!hasLocation&&activeLocation==null&&hasLocationPermission())locate(true);
        if(hasLocation)startTracking();
    }
    @Override protected void onPause(){resumed=false;stopTracking();handler.removeCallbacks(refreshTask);handler.removeCallbacks(autoSearch);super.onPause();}
    @Override protected void onDestroy(){
        stopLocation();if(placesSource!=null)placesSource.cancel();if(routes!=null)routes.cancel();super.onDestroy();
    }
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    int dim(int x){return x<0?x:dp(x);}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void pad(View v,int l,int t,int r,int b){v.setPaddingRelative(dp(l),dp(t),dp(r),dp(b));}
    void add(LinearLayout l,View v,int w,int h){l.addView(v,dim(w),dim(h));}
    void margin(LinearLayout l,View v,int w,int h,int left,int top,int right,int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dim(w),dim(h));p.setMarginStart(dp(left));p.setMarginEnd(dp(right));p.topMargin=dp(top);p.bottomMargin=dp(bottom);l.addView(v,p);
    }
    void weight(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,WRAP,1));}
    GradientDrawable shape(int color,int radius,int border){
        GradientDrawable s=new GradientDrawable();s.setColor(color);s.setCornerRadius(dp(radius));if(border!=0)s.setStroke(dp(1),border);return s;
    }
    void bg(View v,int color,int radius,int border){v.setBackground(shape(color,radius,border));}
    void glass(View v,int radius,boolean ripple){
        GlassSurface surface=new GlassSurface(v,map,SURFACE,dp(radius),()->page==0);
        if(ripple)v.setBackground(new RippleDrawable(ColorStateList.valueOf((ACCENT&0x00ffffff)|0x30000000),surface,null));
        else v.setBackground(surface);
    }
    void clickable(View v,int color,int radius,int border,Runnable action){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf((ACCENT&0x00ffffff)|0x30000000),shape(color,radius,border),null));
        v.setOnClickListener(w->action.run());v.setFocusable(true);
        v.setOnTouchListener((view,event)->{
            if(!ValueAnimator.areAnimatorsEnabled()||getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("reduceMotion",false))return false;
            int a=event.getActionMasked();
            if(a==android.view.MotionEvent.ACTION_DOWN){
                view.animate().cancel();view.animate().scaleX(.97f).scaleY(.97f).setDuration(90)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            }else if(a==android.view.MotionEvent.ACTION_UP||a==android.view.MotionEvent.ACTION_CANCEL){
                view.animate().cancel();view.animate().scaleX(1).scaleY(1).setDuration(180)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(.65f)).start();
            }
            return false;
        });
    }
    TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(tr(s));t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
    }
    TextView display(String s,int size){
        TextView t=label(s,size,TEXT,false);
        t.setTypeface(Build.VERSION.SDK_INT>=28?Typeface.create(Typeface.create("sans-serif",Typeface.NORMAL),600,false):
            Typeface.create("sans-serif-medium",Typeface.NORMAL));
        if(!Words.arabic)t.setLetterSpacing(-.025f);return t;
    }
    Glyph glyph(String name,int color){return new Glyph(this,name,color);}
    TextView action(String s,int color,int text,Runnable run){
        TextView t=label(s,15,text,true);t.setGravity(Gravity.CENTER);pad(t,12,10,12,10);clickable(t,color,14,0,run);return t;
    }
    FrameLayout.LayoutParams frame(int w,int h,int gravity,int x,int y){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dim(w),dim(h),gravity);
        if((gravity&Gravity.RIGHT)==Gravity.RIGHT)p.rightMargin=dp(x);else p.leftMargin=dp(x);
        if((gravity&Gravity.BOTTOM)==Gravity.BOTTOM)p.bottomMargin=dp(y);else p.topMargin=dp(y);return p;
    }
    FrameLayout.LayoutParams wideFrame(int height,int gravity,int side,int vertical){
        FrameLayout.LayoutParams p=frame(MATCH,height,gravity,0,vertical);
        p.leftMargin=dp(side);p.rightMargin=dp(side);return p;
    }
    void buildScreen(){
        root=column();root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,in)->{
                android.graphics.Insets bars=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                int bottom=Math.max(bars.bottom,in.getInsets(WindowInsets.Type.ime()).bottom);
                v.setPadding(bars.left,bars.top,bars.right,bottom);return in;
            });
        }
        setContentView(root);
        pages=new FrameLayout(this);root.addView(pages,new LinearLayout.LayoutParams(MATCH,0,1));
        mapFrame=new FrameLayout(this);pages.addView(mapFrame,new FrameLayout.LayoutParams(MATCH,MATCH));
        map=new NearliMap(this,new NearliMap.Listener(){
            public void selected(Place p){clearRoute();selected=p;render();}
            public void cluster(List<Place> places){showCluster(places);}
            public void picked(double lat,double lng){finishPick(lat,lng);}
            public void interactionStarted(){cameraTouched=true;if(guiding)following=false;}
            public void moved(boolean user){
                if(user){
                    selected=null;cameraTouched=true;
                    if(!currentQuery()){placesSource.cancel();placesLoading=false;placeError=null;osmPlaces=new ArrayList<>();}
                    handler.removeCallbacks(autoSearch);
                    if(!currentQuery()&&map.localZoom())handler.postDelayed(autoSearch,1200);
                }
                render();
                if(!user){refresh();if(!currentQuery())loadPlaces();}
            }
            public void tileState(boolean loaded,boolean failed){
                if(mapStatus==null)return;
                mapStatus.setVisibility(loaded?View.GONE:View.VISIBLE);
                TextView message=(TextView)mapStatus.getChildAt(0);
                message.setText(tr(failed?"Map could not load. Check your internet connection.":"Loading map…"));
                mapStatus.getChildAt(1).setVisibility(failed?View.VISIBLE:View.GONE);
            }
        });
        mapFrame.addView(map,new FrameLayout.LayoutParams(MATCH,MATCH));
        LinearLayout tools=column();glass(tools,24,false);tools.setElevation(dp(5));
        mapFrame.addView(tools,frame(48,WRAP,Gravity.TOP|Gravity.RIGHT,12,12));
        tool(tools,"plus","Zoom in",()->map.zoom(1));tool(tools,"minus","Zoom out",()->map.zoom(-1));
        browseOverlays.add(tools);
        Glyph locateButton=glyph("locate",ACCENT);locateButton.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        locateButton.setContentDescription(tr("Use my location"));
        clickable(locateButton,SURFACE,24,0,()->requestLocation(false));glass(locateButton,24,true);locateButton.setElevation(dp(5));
        mapFrame.addView(locateButton,frame(48,48,Gravity.TOP|Gravity.RIGHT,12,120));browseOverlays.add(locateButton);
        TextView tilt=action(map.is3D()?"3D":"2D",Color.TRANSPARENT,ACCENT,()->{});
        tilt.setContentDescription(tr("Switch map perspective"));
        clickable(tilt,SURFACE,24,0,()->{map.toggle3D();tilt.setText(map.is3D()?"3D":"2D");});glass(tilt,24,true);
        tilt.setElevation(dp(5));mapFrame.addView(tilt,frame(48,48,Gravity.TOP|Gravity.RIGHT,12,176));browseOverlays.add(tilt);
        mapStatus=column();bg(mapStatus,SURFACE,14,LINE);pad(mapStatus,14,12,14,12);
        TextView status=label("Loading map…",15,TEXT,true);status.setGravity(Gravity.CENTER);add(mapStatus,status,MATCH,WRAP);
        margin(mapStatus,action("Retry",PANEL,TEXT,()->map.retry()),MATCH,44,0,6,0,0);
        mapStatus.getChildAt(1).setVisibility(View.GONE);
        mapFrame.addView(mapStatus,frame(WRAP,WRAP,Gravity.CENTER,0,0));
        mapPreview=column();mapFrame.addView(mapPreview,wideFrame(WRAP,Gravity.BOTTOM|Gravity.LEFT,10,92));
        exploreSheet=new ExploreSheet();
        mapFrame.addView(exploreSheet,wideFrame(WRAP,Gravity.BOTTOM|Gravity.LEFT,12,92));
        browseOverlays.add(exploreSheet);
        routePanel=column();bg(routePanel,SURFACE,18,LINE);pad(routePanel,15,12,15,12);routePanel.setElevation(dp(4));
        mapFrame.addView(routePanel,wideFrame(WRAP,Gravity.BOTTOM|Gravity.LEFT,12,96));routePanel.setVisibility(View.GONE);
        guidanceBanner=row();bg(guidanceBanner,ACCENT,20,0);pad(guidanceBanner,16,12,16,12);
        guidanceBanner.setElevation(dp(6));
        mapFrame.addView(guidanceBanner,wideFrame(WRAP,Gravity.TOP|Gravity.LEFT,12,12));
        guidanceBanner.setVisibility(View.GONE);
        searchArea=action("Search this area",TEAL,ON_ACCENT,this::mapAreaAction);
        searchArea.setElevation(dp(4));
        mapFrame.addView(searchArea,frame(WRAP,48,Gravity.TOP|Gravity.CENTER_HORIZONTAL,0,66));
        searchArea.setVisibility(View.GONE);
        TextView credit=label(getString(R.string.map_attribution_label),11,TEXT,false);pad(credit,7,3,7,3);bg(credit,SURFACE,4,0);
        credit.setOnClickListener(v->openLink(getString(R.string.map_attribution_url)));
        mapFrame.addView(credit,frame(WRAP,WRAP,Gravity.BOTTOM|Gravity.RIGHT,3,76));
        pickBanner=row();bg(pickBanner,TEAL,10,0);pad(pickBanner,10,5,5,5);
        pickText=label("Tap the map to set the shop location",15,ON_ACCENT,true);weight(pickBanner,pickText);
        add(pickBanner,action("Cancel",SURFACE,TEXT,()->finishPick(HOME_LAT,HOME_LNG,false)),WRAP,WRAP);
        mapFrame.addView(pickBanner,wideFrame(WRAP,Gravity.BOTTOM|Gravity.LEFT,12,96));pickBanner.setVisibility(View.GONE);

        nearbyPage=column();FrameLayout.LayoutParams contentPage=new FrameLayout.LayoutParams(MATCH,MATCH);contentPage.bottomMargin=dp(82);pages.addView(nearbyPage,contentPage);
        LinearLayout results=nearbyPage;pad(results,18,22,18,12);
        add(results,display("Nearby places",30),MATCH,WRAP);
        LinearLayout searchField=row();bg(searchField,SURFACE,14,LINE);pad(searchField,12,0,12,0);margin(results,searchField,MATCH,54,0,16,0,0);
        add(searchField,glyph("search",MUTED),24,24);search=new EditText(this);search.setSingleLine(true);search.setTextColor(TEXT);
        search.setHintTextColor(MUTED);search.setTextSize(17);search.setHint(tr("Search names or addresses"));
        search.setBackgroundColor(Color.TRANSPARENT);pad(search,9,0,0,0);weight(searchField,search);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,id,event)->{
            if(id==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH||
                (event!=null&&event.getKeyCode()==android.view.KeyEvent.KEYCODE_ENTER&&event.getAction()==android.view.KeyEvent.ACTION_DOWN)){
                ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
                loadPlaces();return true;
            }
            return false;
        });
        add(searchField,action("Search",PANEL,TEXT,()->{
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
            loadPlaces();
        }),WRAP,42);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int b,int c){render();}
            public void afterTextChanged(Editable e){}
        });
        HorizontalScrollView nearbyCategories=new HorizontalScrollView(this);nearbyCategories.setHorizontalScrollBarEnabled(false);
        nearbyChips=row();nearbyCategories.addView(nearbyChips);margin(results,nearbyCategories,MATCH,56,0,10,0,0);
        margin(results,action("Find an area",PANEL,TEXT,this::findArea),MATCH,46,0,6,0,0);
        LinearLayout head=row();margin(results,head,MATCH,WRAP,0,16,0,0);
        resultTitle=label("Nearby markets",21,TEXT,true);weight(head,resultTitle);
        connection=label("",13,MUTED,true);add(head,connection,WRAP,WRAP);
        FrameLayout resultsBody=new FrameLayout(this);
        LinearLayout.LayoutParams listSpace=new LinearLayout.LayoutParams(MATCH,0,1);listSpace.topMargin=dp(12);results.addView(resultsBody,listSpace);
        resultList=new ListView(this);resultList.setCacheColorHint(Color.TRANSPARENT);
        resultList.setDivider(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));resultList.setDividerHeight(dp(8));
        resultsBody.addView(resultList,new FrameLayout.LayoutParams(MATCH,MATCH));
        emptyResults=column();resultsBody.addView(emptyResults,new FrameLayout.LayoutParams(MATCH,WRAP));resultList.setEmptyView(emptyResults);
        resultAdapter=new BaseAdapter(){
            public int getCount(){return shownResults.size();}
            public Object getItem(int position){return shownResults.get(position);}
            public long getItemId(int position){return position;}
            public View getView(int position,View convert,ViewGroup parent){
                PlaceRow card=convert instanceof PlaceRow?(PlaceRow)convert:new PlaceRow();
                card.bind(shownResults.get(position));return card;
            }
        };
        resultList.setAdapter(resultAdapter);
        resultList.setOnItemClickListener((parent,view,position,id)->{
            if(position>=shownResults.size())return;
            clearRoute();Place p=shownResults.get(position);selected=p;map.center(p.lat,p.lng);showPage(0);render();
        });
        buildSettings();
        nav=row();glass(nav,30,false);nav.setElevation(dp(10));pad(nav,8,4,8,4);
        pages.addView(nav,wideFrame(66,Gravity.BOTTOM|Gravity.LEFT,14,9));
        renderChips();showPage(0);
    }
    void openLink(String url){
        try{startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(Exception e){message("No browser is available on this device.");}
    }
    void openGoogleMaps(String url){
        android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url));
        intent.setPackage("com.google.android.apps.maps");
        try{startActivity(intent);}
        catch(android.content.ActivityNotFoundException e){openLink(url);}
    }
    void googleNearby(){
        String term=page==1&&search!=null?search.getText().toString().trim():"";
        if(term.isEmpty())term=category>=0?Place.LABELS[category]:"shops";
        Double lat=null,lng=null;
        if(map!=null&&map.localZoom()){lat=map.latitude();lng=map.longitude();}
        else if(hasLocation){lat=userLat;lng=userLng;}
        openGoogleMaps(GoogleMapsLinks.search(term,lat,lng));
    }
    private static final java.util.concurrent.ExecutorService GEOCODING=java.util.concurrent.Executors.newSingleThreadExecutor();
    void findArea(){
        EditText field=new EditText(this);field.setSingleLine(true);field.setHint(tr("City or neighborhood"));
        LinearLayout content=dialogBody();add(content,field,MATCH,WRAP);
        new AlertDialog.Builder(this).setTitle(tr("Find an area")).setView(content)
            .setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Search"),(d,w)->{
                String query=field.getText().toString().trim();if(query.isEmpty())return;
                message("Finding area…");
                GEOCODING.execute(()->{
                    List<android.location.Address> matches=null;
                    try{
                        if(android.location.Geocoder.isPresent())
                            matches=new ArrayList<>(new android.location.Geocoder(getApplicationContext(),Locale.getDefault()).getFromLocationName(query,5));
                    }catch(Exception ignored){}
                    final List<android.location.Address> found=matches;
                    handler.post(()->{
                        if(isFinishing()||isDestroyed())return;
                        if(found!=null)found.removeIf(a->!a.hasLatitude()||!a.hasLongitude());
                        if(found==null||found.isEmpty()){
                            new AlertDialog.Builder(this).setMessage(tr("Area search unavailable. Search in Google Maps instead?"))
                                .setNegativeButton(tr("Cancel"),null)
                                .setPositiveButton(tr("Search in Google Maps"),(a,b)->openGoogleMaps(GoogleMapsLinks.search(query,null,null))).show();
                            return;
                        }
                        String[] labels=new String[found.size()];
                        for(int i=0;i<found.size();i++){
                            android.location.Address a=found.get(i);
                            labels[i]=a.getMaxAddressLineIndex()>=0?a.getAddressLine(0):a.getLocality();
                            if(labels[i]==null)labels[i]=a.getLatitude()+", "+a.getLongitude();
                        }
                        new AlertDialog.Builder(this).setTitle(tr("Find an area")).setItems(labels,(a,i)->{
                            android.location.Address loc=found.get(i);
                            clearRoute();selected=null;category=-1;search.setText("");renderChips();showPage(0);
                            map.focus(loc.getLatitude(),loc.getLongitude(),15);
                        }).setNegativeButton(tr("Cancel"),null).show();
                    });
                });
            }).show();
    }
    void dialPlace(Place p){
        try{startActivity(new android.content.Intent(android.content.Intent.ACTION_DIAL,
            android.net.Uri.fromParts("tel",p.phone,null)));}
        catch(android.content.ActivityNotFoundException e){message("No phone app is available on this device.");}
    }
    void openSearch(){
        category=-1;selected=null;search.setText("");renderChips();showPage(1);
        search.requestFocus();search.post(()->{
            if(page==1)((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(search,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
    }
    void pickingMode(boolean active){
        picking=active;map.setPicking(active);pickBanner.setVisibility(active?View.VISIBLE:View.GONE);
        for(View v:browseOverlays)v.setVisibility(active?View.GONE:View.VISIBLE);
        if(routePanel!=null)routePanel.setVisibility(!active&&routeTarget!=null?View.VISIBLE:View.GONE);
        render();
    }
    void showPage(int next){
        int old=page;page=next;
        mapFrame.setVisibility(next==0?View.VISIBLE:View.GONE);
        nearbyPage.setVisibility(next==1?View.VISIBLE:View.GONE);
        settingsPage.setVisibility(next==2?View.VISIBLE:View.GONE);
        if(next!=1){
            search.clearFocus();
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
        }
        renderNav();
        if(next==1&&resultList!=null)render();
        if(previousPage!=-1&&old!=next&&!picking){
            if(old==0&&next==1&&ValueAnimator.areAnimatorsEnabled()&&!getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("reduceMotion",false)){
                nearbyPage.animate().cancel();nearbyPage.setTranslationX(-getResources().getDisplayMetrics().widthPixels*.24f);
                nearbyPage.setTranslationY(0);nearbyPage.setAlpha(.75f);
                nearbyPage.animate().translationX(0).alpha(1).setDuration(260)
                    .setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
            }else enter(next==0?mapFrame:next==1?nearbyPage:settingsPage,0);
        }
        previousPage=next;
        if(next==1&&!currentQuery())loadPlaces();
        if(next==0&&hasLocation&&!locationCentered&&!cameraTouched&&!picking){
            locationCentered=true;map.focus(userLat,userLng,15);
        }
    }
    /** A nonmodal map panel. Dragging its handle leaves the map available behind it. */
    final class ExploreSheet extends LinearLayout {
        private final LinearLayout body, categories, rows;
        private final View handle;
        private android.animation.ValueAnimator settle;
        private float downY, downHeight;
        private boolean dragging, expanded;
        private int displayedCategory=-2;
        private String rowKey="";
        private final int collapsed=82;

        ExploreSheet(){
            super(MainActivity.this);
            setOrientation(VERTICAL);
            bg(this,SURFACE,26,LINE);setElevation(dp(8));setClipToOutline(true);
            FrameLayout grip=new FrameLayout(MainActivity.this);
            handle=new View(MainActivity.this);bg(handle,LINE,4,0);
            grip.addView(handle,new FrameLayout.LayoutParams(dp(38),dp(4),Gravity.CENTER));
            grip.setContentDescription(tr("Expand or collapse nearby places"));
            grip.setOnClickListener(v->setExpanded(!expanded,true));
            add(this,grip,MATCH,23);
            LinearLayout field=row();pad(field,13,0,13,0);
            clickable(field,PANEL,16,0,MainActivity.this::openSearch);
            add(field,glyph("search",MUTED),24,24);
            TextView hint=label("Search nearby",17,MUTED,false);
            pad(hint,9,0,0,0);weight(field,hint);
            margin(this,field,MATCH,47,12,0,12,10);
            body=column();pad(body,14,0,14,12);
            add(this,body,MATCH,MATCH);body.setVisibility(GONE);
            HorizontalScrollView strip=new HorizontalScrollView(MainActivity.this);
            strip.setHorizontalScrollBarEnabled(false);
            categories=row();strip.addView(categories);add(body,strip,MATCH,48);
            LinearLayout title=row();margin(body,title,MATCH,42,0,4,0,0);
            weight(title,display("Nearby places",20));
            add(title,action("See all",Color.TRANSPARENT,ACCENT,()->showPage(1)),WRAP,40);
            ScrollView scrollRows=new ScrollView(MainActivity.this);
            scrollRows.setFillViewport(false);rows=column();scrollRows.addView(rows);
            add(body,scrollRows,MATCH,MATCH);
            rebuildCategories();
        }
        void rebuildCategories(){
            displayedCategory=category;
            categories.removeAllViews();
            for(int i=-1;i<Place.KEYS.length;i++){
                final int n=i;LinearLayout chip=row();pad(chip,10,0,11,0);
                clickable(chip,i==category?SOFT:SURFACE,19,i==category?0:LINE,()->{
                    if(category==n)return;
                    category=n;selected=null;search.setText("");
                    rebuildCategories();renderChips();render();loadPlaces();
                });
                add(chip,glyph(i<0?"list":Place.KEYS[i],ACCENT),21,21);
                TextView name=label(i<0?"All places":Place.LABELS[i],15,i==category?ACCENT:TEXT,true);
                pad(name,6,0,0,0);add(chip,name,WRAP,WRAP);
                margin(categories,chip,WRAP,36,0,0,7,0);
            }
        }
        int expandedHeight(){
            int available=mapFrame==null?getResources().getDisplayMetrics().heightPixels:mapFrame.getHeight();
            if(available<=0)available=getResources().getDisplayMetrics().heightPixels;
            return Math.max(dp(collapsed),Math.min((int)(available*.56f),available-dp(112)));
        }
        void height(float value){
            ViewGroup.LayoutParams lp=getLayoutParams();if(lp==null)return;
            int h=Math.max(dp(collapsed),Math.round(value));
            if(lp.height!=h){lp.height=h;setLayoutParams(lp);}
            body.setVisibility(h>dp(collapsed)+dp(12)?VISIBLE:GONE);
        }
        void setExpanded(boolean value,boolean animate){
            expanded=value;int target=value?expandedHeight():dp(collapsed);
            if(settle!=null)settle.cancel();
            if(value){rowKey="";updateRows();}
            if(!animate||!ValueAnimator.areAnimatorsEnabled()||
                getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("reduceMotion",false)){
                height(target);return;
            }
            settle=ValueAnimator.ofFloat(getHeight()>0?getHeight():dp(collapsed),target);
            settle.setDuration(260);
            settle.setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f));
            settle.addUpdateListener(a->height((float)a.getAnimatedValue()));settle.start();
        }
        void updateRows(){
            if(displayedCategory!=category)rebuildCategories();
            if(!expanded||rows==null)return;
            List<Place> places=visible();StringBuilder key=new StringBuilder();
            key.append(placesLoading).append('|').append(placeError).append('|').append(category);
            for(int i=0;i<Math.min(8,places.size());i++){
                Place p=places.get(i);key.append('|').append(p.id).append(p.statusLabel()).append(distanceText(p));
            }
            if(rowKey.equals(key.toString()))return;
            rowKey=key.toString();rows.removeAllViews();
            if(places.isEmpty()){
                TextView empty=label(placesLoading?"Finding places…":placeError!=null?placeError:"Search this area to find places.",15,MUTED,false);
                pad(empty,4,12,4,12);add(rows,empty,MATCH,WRAP);
                if(!placesLoading)margin(rows,action("Search this area",PANEL,ACCENT,MainActivity.this::searchThisArea),MATCH,44,0,4,0,0);
                return;
            }
            for(int i=0;i<Math.min(8,places.size());i++){
                Place p=places.get(i);LinearLayout item=row();pad(item,3,7,4,7);
                clickable(item,Color.TRANSPARENT,12,0,()->{
                    clearRoute();selected=p;setExpanded(false,true);map.center(p.lat,p.lng);render();
                });
                Glyph icon=glyph(p.category,ACCENT);bg(icon,SOFT,14,0);add(item,icon,44,44);
                LinearLayout text=column();pad(text,10,0,3,0);weight(item,text);
                add(text,label(p.displayName(),17,TEXT,true),MATCH,WRAP);
                margin(text,label(p.statusLabel()+"  ·  "+distanceText(p),14,MUTED,false),MATCH,WRAP,0,3,0,0);
                add(item,glyph("arrow",MUTED),22,22);add(rows,item,MATCH,WRAP);
                View divider=new View(MainActivity.this);divider.setBackgroundColor(LINE);
                margin(rows,divider,MATCH,1,55,0,0,0);
            }
        }
        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e){
            switch(e.getActionMasked()){
                case android.view.MotionEvent.ACTION_DOWN:
                    downY=e.getRawY();downHeight=getHeight();dragging=false;return false;
                case android.view.MotionEvent.ACTION_MOVE:
                    if(Math.abs(e.getRawY()-downY)>dp(8)&&e.getY()<dp(75)){
                        if(settle!=null)settle.cancel();dragging=true;return true;
                    }
            }
            return super.onInterceptTouchEvent(e);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e){
            if(!dragging)return super.onTouchEvent(e);
            if(e.getActionMasked()==android.view.MotionEvent.ACTION_MOVE){
                height(Math.min(expandedHeight(),Math.max(dp(collapsed),downHeight+downY-e.getRawY())));return true;
            }
            if(e.getActionMasked()==android.view.MotionEvent.ACTION_UP||e.getActionMasked()==android.view.MotionEvent.ACTION_CANCEL){
                dragging=false;
                boolean next=getHeight()>(dp(collapsed)+expandedHeight())/2;
                if(Math.abs(e.getRawY()-downY)>dp(35))next=e.getRawY()<downY;
                setExpanded(next,true);return true;
            }
            return true;
        }
    }
    void renderNav(){
        if(nav==null)return;nav.removeAllViews();
        String[] names={"Map","Nearby","Settings"}, icons={"map","list","settings"};
        for(int i=0;i<3;i++){
            final int n=i;boolean active=page==i;
            LinearLayout item=column();item.setGravity(Gravity.CENTER);
            clickable(item,Color.TRANSPARENT,24,0,()->{if(picking&&n!=0){message("Tap the map to set the shop location");return;}showPage(n);});
            item.setContentDescription(tr(names[i]));item.setSelected(active);
            LinearLayout icon=column();icon.setGravity(Gravity.CENTER);
            if(active)bg(icon,SOFT,18,0);
            add(icon,glyph(icons[i],active?ACCENT:MUTED),34,34);add(item,icon,68,46);
            if(active&&previousPage!=-1&&previousPage!=page&&ValueAnimator.areAnimatorsEnabled()&&
                !getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("reduceMotion",false)){
                icon.setScaleX(.88f);icon.setScaleY(.88f);
                icon.animate().scaleX(1).scaleY(1).setDuration(220)
                    .setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
            }
            nav.addView(item,new LinearLayout.LayoutParams(0,MATCH,1));
        }
    }
    void buildSettings(){
        settingsPage=new ScrollView(this);settingsPage.setFillViewport(true);
        FrameLayout.LayoutParams settingsLayout=new FrameLayout.LayoutParams(MATCH,MATCH);settingsLayout.bottomMargin=dp(82);pages.addView(settingsPage,settingsLayout);
        LinearLayout body=column();pad(body,18,22,18,24);settingsPage.addView(body);
        add(body,display("Settings",30),MATCH,WRAP);
        margin(body,label("Appearance",16,ACCENT,true),MATCH,WRAP,0,22,0,9);
        appearanceControls(body);
        settingRow(body,"Language","English / العربية","",this::languagePicker);
        settingRow(body,"Location","Use my location","",()->requestLocation(false));
        margin(body,label("Shop owners",16,ACCENT,true),MATCH,WRAP,0,22,0,9);
        settingRow(body,"Owner workspace","Sign in or create an account","store",this::ownerEntry);
        settingRow(body,"Shop status reminders","Confirm your shop status","clock",this::enableReminders);
        margin(body,label("Map and connection",16,ACCENT,true),MATCH,WRAP,0,22,0,9);
        settingRow(body,"Map help","About map loading","map",this::mapHelp);
        settingRow(body,"Nearby search privacy","Manage map area sharing","locate",this::privacySettings);
        margin(body,label("Map data © OpenStreetMap contributors",13,MUTED,false),MATCH,WRAP,0,16,0,0);
    }
    void settingRow(LinearLayout body,String title,String subtitle,String icon,Runnable run){
        LinearLayout item=row();pad(item,13,10,10,10);clickable(item,SURFACE,14,LINE,run);
        if(!icon.isEmpty()){add(item,glyph(icon,ACCENT),26,26);}
        LinearLayout text=column();pad(text,icon.isEmpty()?0:10,0,5,0);weight(item,text);
        add(text,label(title,17,TEXT,true),MATCH,WRAP);margin(text,label(subtitle,14,MUTED,false),MATCH,WRAP,0,3,0,0);
        add(item,glyph("arrow",MUTED),22,22);margin(body,item,MATCH,WRAP,0,8,0,0);
    }
    boolean colorsExpanded;
    void appearanceControls(LinearLayout body){
        android.content.SharedPreferences prefs=getSharedPreferences("nearli",MODE_PRIVATE);
        String mode=prefs.getString("themeMode","system");
        LinearLayout modes=row();bg(modes,PANEL,18,LINE);pad(modes,4,4,4,4);
        margin(body,modes,MATCH,54,0,0,0,0);
        String[] values={"system","light","dark"},names={"System","Light","Dark"};
        for(int i=0;i<values.length;i++){
            String value=values[i];boolean active=mode.equals(value);
            weight(modes,action(names[i],active?TEAL:PANEL,active?ON_ACCENT:TEXT,()->{
                if(!value.equals(mode)){prefs.edit().putString("themeMode",value).apply();recreate();}
            }));
        }
        int selectedColor=ThemePalette.index(this);
        LinearLayout colorHeader=row();pad(colorHeader,14,10,12,10);
        LinearLayout colorGrid=column();
        colorGrid.setVisibility(colorsExpanded?View.VISIBLE:View.GONE);
        clickable(colorHeader,SURFACE,14,LINE,()->{
            android.transition.AutoTransition transition=new android.transition.AutoTransition();
            transition.setDuration(190);
            if(!prefs.getBoolean("reduceMotion",false))
                android.transition.TransitionManager.beginDelayedTransition(body,transition);
            colorsExpanded=!colorsExpanded;
            colorGrid.setVisibility(colorsExpanded?View.VISIBLE:View.GONE);
            colorHeader.setSelected(colorsExpanded);
            View arrow=colorHeader.getChildAt(colorHeader.getChildCount()-1);
            arrow.animate().rotation(colorsExpanded?180:0).setDuration(190).start();
        });
        FrameLayout preview=new FrameLayout(this);bg(preview,ThemePalette.COLORS[selectedColor],12,0);
        add(colorHeader,preview,24,24);
        LinearLayout colorText=column();pad(colorText,12,0,5,0);weight(colorHeader,colorText);
        add(colorText,label("UI color",17,TEXT,true),MATCH,WRAP);
        margin(colorText,label(ThemePalette.NAMES[selectedColor],14,MUTED,false),MATCH,WRAP,0,2,0,0);
        View colorArrow=glyph("chevron",MUTED);colorArrow.setRotation(colorsExpanded?180:0);
        add(colorHeader,colorArrow,24,24);colorHeader.setSelected(colorsExpanded);
        margin(body,colorHeader,MATCH,WRAP,0,16,0,0);
        margin(body,colorGrid,MATCH,WRAP,0,6,0,0);
        for(int start=0;start<ThemePalette.COLORS.length;start+=4){
            LinearLayout colors=row();add(colorGrid,colors,MATCH,76);
            for(int j=0;j<4;j++){
                int i=start+j;if(i>=ThemePalette.COLORS.length)break;
                final int index=i;boolean active=i==selectedColor;
                LinearLayout cell=column();cell.setGravity(Gravity.CENTER);
                clickable(cell,active?SOFT:BG,14,active?ACCENT:0,()->{
                    if(index!=selectedColor){prefs.edit().putInt("themeColor",index).apply();recreate();}
                });
                cell.setContentDescription(tr(ThemePalette.NAMES[i]));cell.setSelected(active);
                FrameLayout swatch=new FrameLayout(this);bg(swatch,ThemePalette.COLORS[i],20,0);
                if(active)swatch.addView(glyph("check",Color.WHITE),new FrameLayout.LayoutParams(MATCH,MATCH));
                add(cell,swatch,36,36);
                TextView name=label(ThemePalette.NAMES[i],12,active?ACCENT:MUTED,active);
                name.setGravity(Gravity.CENTER);margin(cell,name,MATCH,WRAP,0,4,0,0);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,MATCH,1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));colors.addView(cell,lp);
            }
        }
    }
    void mapHelp(){
        new AlertDialog.Builder(this).setTitle(tr("Map help"))
            .setMessage(tr("The map uses OpenStreetMap. No API key is needed. Connect to the internet and tap Retry if tiles do not load. Search this area after moving the map to find places. OpenStreetMap places have unconfirmed status until an owner adds and confirms a listing."))
            .setNegativeButton(tr("Close"),null)
            .setPositiveButton(tr("Map attribution"),(d,w)->openLink(getString(R.string.map_attribution_url))).show();
    }
    void placeServiceSettings(){
        LinearLayout body=dialogBody();
        add(body,label("Nearby search uses an OpenStreetMap Overpass service. The public endpoint is for limited use. Set your own hosted endpoint before publishing.",15,MUTED,false),MATCH,WRAP);
        EditText endpoint=field(body,"Service address",placesSource.endpoint(),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        endpoint.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        TextView error=label("",14,RED,false);margin(body,error,MATCH,WRAP,0,8,0,0);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(tr("Place data service")).setView(body)
            .setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Save"),null).create();
        dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String s=endpoint.getText().toString().trim();android.net.Uri uri=android.net.Uri.parse(s);
            if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getQuery()!=null||uri.getFragment()!=null){
                error.setText(tr("Enter a valid HTTPS service address."));return;
            }
            placesSource.setEndpoint(s);placesLoading=false;placeError=null;queryCategory=-1;osmPlaces=new ArrayList<>();
            getSharedPreferences("nearli",MODE_PRIVATE).edit().remove("nearbyConsent").apply();consentPrompted=false;
            dialog.dismiss();render();
        });
    }
    boolean nearbyConsent(){return getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("nearbyConsent",false);}
    String serviceHost(){
        String host=android.net.Uri.parse(placesSource.endpoint()).getHost();return host==null?"OpenStreetMap":host;
    }
    void askPlaceConsent(){
        if(consentOpen)return;consentOpen=true;consentPrompted=true;
        new AlertDialog.Builder(this).setTitle(tr("Enable nearby search"))
            .setMessage(tr("To find places, Nearli sends the map center and selected category to this service.")+"\n\n"+serviceHost())
            .setNegativeButton(tr("Browse map"),null).setPositiveButton(tr("Allow search"),(d,w)->{
                getSharedPreferences("nearli",MODE_PRIVATE).edit().putBoolean("nearbyConsent",true).apply();
                loadPlaces();
            }).setOnDismissListener(d->consentOpen=false).show();
    }
    void searchThisArea(){
        refresh();
        if(!nearbyConsent()){askPlaceConsent();return;}loadPlaces();
    }
    void mapAreaAction(){
        if(currentQuery()&&!placesLoading&&placeError==null&&visible().isEmpty()){showPage(1);return;}
        searchThisArea();
    }
    void privacySettings(){
        boolean enabled=nearbyConsent();
        new AlertDialog.Builder(this).setTitle(tr("Nearby search privacy"))
            .setMessage(tr("To find places, Nearli sends the map center and selected category to this service.")+"\n\n"+serviceHost())
            .setNegativeButton(tr("Close"),null).setPositiveButton(tr(enabled?"Disable search":"Allow search"),(d,w)->{
                if(!enabled){
                    getSharedPreferences("nearli",MODE_PRIVATE).edit().putBoolean("nearbyConsent",true).apply();
                    consentPrompted=false;if(map.localZoom())loadPlaces();
                }else{
                    getSharedPreferences("nearli",MODE_PRIVATE).edit().putBoolean("nearbyConsent",false).apply();
                    placesSource.cancel();placesLoading=false;placeError=null;queryCategory=-1;osmPlaces=new ArrayList<>();
                    consentPrompted=true;render();
                }
            }).show();
    }

    void tool(LinearLayout tools,String icon,String desc,Runnable run){
        if(tools.getChildCount()>0)separator(tools);
        Glyph b=glyph(icon,TEXT);b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);b.setContentDescription(tr(desc));
        clickable(b,Color.TRANSPARENT,0,0,run);add(tools,b,48,48);
    }
    void separator(LinearLayout parent){
        View line=new View(this);line.setBackgroundColor(LINE);margin(parent,line,MATCH,1,7,0,7,0);
    }
    void renderChips(){
        if(nearbyChips==null)return;
        for(LinearLayout strip:new LinearLayout[]{nearbyChips}){
            if(strip==null)continue;strip.removeAllViews();
            for(int i=-1;i<Place.KEYS.length;i++){
                final int n=i;LinearLayout b=row();pad(b,10,0,12,0);
                clickable(b,i==category?SOFT:SURFACE,22,i==category?0:LINE,()->{
                    if(category==n)return;category=n;selected=null;
                    if(search!=null)search.setText("");
                    renderChips();render();loadPlaces();
                });
                add(b,glyph(i<0?"list":Place.KEYS[i],ACCENT),22,22);
                TextView t=label(i<0?"All places":Place.LABELS[i],15,i==category?ACCENT:TEXT,true);pad(t,5,0,0,0);add(b,t,WRAP,WRAP);margin(strip,b,WRAP,40,0,0,8,0);
            }
        }
    }
    String normalized(String s){return Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace('ı','i'),Normalizer.Form.NFD).replaceAll("\\p{M}","");}
    boolean matchesSearch(Place p,String query){
        String text=normalized(p.name+" "+p.address+" "+p.displayName()+" "+p.displayAddress());
        for(String word:query.split("\\s+"))if(!text.contains(word))return false;
        return true;
    }
    List<Place> visible(){
        List<Place> list=new ArrayList<>();String q=search==null?"":normalized(search.getText().toString().trim());
        double lat=map.latitude(),lng=map.longitude();
        List<Place> combined=new ArrayList<>(ownerPlaces);
        java.util.HashMap<String,List<Place>> byName=new java.util.HashMap<>();
        for(Place owner:ownerPlaces){
            String key=owner.category+"|"+normalized(owner.name);
            if(!byName.containsKey(key))byName.put(key,new ArrayList<>());
            byName.get(key).add(owner);
        }
        for(Place p:osmPlaces){
            boolean duplicate=false;
            List<Place> matches=byName.get(p.category+"|"+normalized(p.name));
            if(matches!=null)for(Place owner:matches)
                if(Place.distance(owner.lat,owner.lng,p.lat,p.lng)<.12){duplicate=true;break;}
            if(!duplicate)combined.add(p);
        }
        MapBounds bounds=map.bounds();
        int typed=category<0&&search!=null?Place.searchCategory(search.getText().toString()):-1;
        int filter=typed>=0?typed:category;
        for(Place p:combined) if((filter<0||p.categoryIndex()==filter) && bounds.contains(p.lat,p.lng) &&
                (typed>=0||matchesSearch(p,q))) list.add(p);
        list.sort(Comparator.comparingDouble(p->Place.distance(lat,lng,p.lat,p.lng)));return list;
    }
    boolean currentQuery(){
        return queryCategory==category && queryBounds!=null && queryBounds.covers(map.bounds());
    }
    void loadPlaces(){
        if(map==null||placesSource==null||!map.localZoom()||picking||routeTarget!=null)return;
        if(!nearbyConsent()){if(!consentPrompted)askPlaceConsent();return;}
        MapBounds bounds=map.bounds();int cat=category;
        if(!bounds.reasonable()){placeError="Zoom in on the map to search this area.";placesLoading=false;render();return;}
        String query=search.getText().toString().trim();
        if(query.length()>80)query=query.substring(0,80);
        queryBounds=bounds;queryCategory=category;placesLoading=true;placeError=null;
        int typed=cat<0?Place.searchCategory(query):-1;
        if(typed>=0){cat=typed;query="";}
        osmPlaces=new ArrayList<>();render();
        placesSource.lookup(bounds,cat,query,(found,error)->{
            if(isDestroyed()||isFinishing())return;
            placesLoading="Showing saved results while updating…".equals(error);
            placeError=placesLoading?null:error;
            if(found!=null)osmPlaces=found;
            render();
        });
    }
    String distanceText(Place p){
        double d=Place.distance(hasLocation?userLat:map.latitude(),hasLocation?userLng:map.longitude(),p.lat,p.lng);
        return d<1?Words.number(Math.round(d*100)*10,0)+(Words.arabic?" م":" m"):Words.number(d,1)+(Words.arabic?" كم":" km");
    }
    int statusColor(Place p){return p.liveStatus().equals("open")?GREEN:p.liveStatus().equals("closed")?RED:AMBER;}
    final class PlaceRow extends LinearLayout {
        final FrameLayout icon;
        final TextView title,meta;
        String iconName="";
        PlaceRow(){
            super(MainActivity.this);setGravity(Gravity.CENTER_VERTICAL);pad(this,12,10,10,10);setMinimumHeight(dp(68));
            icon=new FrameLayout(MainActivity.this);bg(icon,SOFT,14,0);add(this,icon,48,48);
            LinearLayout text=column();pad(text,11,0,4,0);weight(this,text);
            title=label("",18,TEXT,true);add(text,title,MATCH,WRAP);
            meta=label("",15,MUTED,false);margin(text,meta,MATCH,WRAP,0,5,0,0);
            add(this,glyph("arrow",MUTED),23,23);
        }
        void bind(Place p){
            bg(this,p==selected?PANEL:SURFACE,16,p==selected?ACCENT:LINE);
            if(!iconName.equals(p.category)){
                iconName=p.category;icon.removeAllViews();
                icon.addView(glyph(p.category,ACCENT),new FrameLayout.LayoutParams(MATCH,MATCH));
            }
            title.setText(p.displayName());meta.setText(p.statusLabel()+"  ·  "+distanceText(p));meta.setTextColor(statusColor(p));
        }
    }
    void render(){
        if(map==null||resultList==null||search==null)return;
        List<Place> list=visible();
        if(selected!=null && !list.contains(selected))selected=null;
        map.setPlaces(list,selected);
        if(exploreSheet!=null){
            if((selected!=null||picking||routeTarget!=null)&&exploreSheet.expanded)exploreSheet.setExpanded(false,false);
            exploreSheet.setVisibility(selected==null&&!picking&&routeTarget==null?View.VISIBLE:View.GONE);
            exploreSheet.updateRows();
        }
        resultTitle.setText(category<0?tr("Nearby places"):tr(Place.LABELS[category]));
        connection.setText(tr(placesLoading?"Searching…":
            "Showing saved results. Check your connection to refresh.".equals(placeError)?"Saved results":
            placeError!=null?"Unavailable":""));
        connection.setTextColor(placeError!=null?AMBER:MUTED);
        if(searchArea!=null){
            boolean noResults=currentQuery()&&!placesLoading&&placeError==null&&list.isEmpty();
            boolean show=map.localZoom()&&!picking&&selected==null&&(!currentQuery()||placesLoading||placeError!=null||noResults);
            searchArea.setVisibility(show&&routeTarget==null?View.VISIBLE:View.GONE);
            searchArea.setText(tr(placesLoading&&currentQuery()?"Finding places…":placeError!=null&&currentQuery()?"Retry":noResults?"No places found · View nearby":"Search this area"));
            searchArea.setEnabled(!placesLoading||!currentQuery());
        }
        if(mapPreview!=null){
            mapPreview.setVisibility(selected!=null&&!picking?View.VISIBLE:View.GONE);
            if(selected==null||selected.id!=expandedPlaceId)expandedPlaceId=Double.NaN;
            boolean expanded=selected!=null&&selected.id==expandedPlaceId;
            String nextKey=selected==null||picking?"":selected.id+"|"+selected.statusLabel()+"|"+selected.displayAddress()+"|"+distanceText(selected)+"|"+expanded;
            if(!nextKey.equals(previewKey)){
            previewKey=nextKey;
            mapPreview.removeAllViews();
            if(selected!=null&&!picking){
                if(expanded){
                    add(mapPreview,expandedPlaceCard(selected),MATCH,WRAP);
                }else{
                Place p=selected;LinearLayout card=column();pad(card,16,14,16,16);card.setElevation(dp(7));
                clickable(card,SURFACE,26,0,()->showDetails(p));add(mapPreview,card,MATCH,WRAP);
                FrameLayout grip=new FrameLayout(this);View handle=new View(this);bg(handle,LINE,4,0);
                grip.addView(handle,new FrameLayout.LayoutParams(dp(36),dp(4),Gravity.CENTER));
                grip.setContentDescription(tr("Expand details"));
                grip.setOnClickListener(v->showDetails(p));
                grip.setOnTouchListener(new View.OnTouchListener(){
                    float start;
                    public boolean onTouch(View v,android.view.MotionEvent e){
                        if(e.getActionMasked()==android.view.MotionEvent.ACTION_DOWN){start=e.getRawY();return true;}
                        if(e.getActionMasked()==android.view.MotionEvent.ACTION_UP){
                            if(start-e.getRawY()>dp(20))showDetails(p);else v.performClick();return true;
                        }
                        return true;
                    }
                });
                add(card,grip,MATCH,24);
                LinearLayout heading=row();add(card,heading,MATCH,WRAP);
                Glyph icon=glyph(p.category,ACCENT);bg(icon,SOFT,17,0);add(heading,icon,52,52);
                LinearLayout text=column();pad(text,12,0,5,0);weight(heading,text);
                add(text,display(p.displayName(),20),MATCH,WRAP);
                margin(text,label(distanceText(p),14,MUTED,false),MATCH,WRAP,0,4,0,0);
                Glyph close=glyph("close",MUTED);close.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
                close.setContentDescription(tr("Close"));clickable(close,PANEL,22,0,()->{selected=null;render();});add(heading,close,44,44);
                LinearLayout info=row();margin(card,info,MATCH,WRAP,0,10,0,0);
                TextView status=label(p.statusLabel(),14,statusColor(p),true);pad(status,10,6,10,6);bg(status,PANEL,14,0);
                add(info,status,WRAP,WRAP);
                TextView address=label(p.displayAddress(),14,MUTED,false);pad(address,9,0,0,0);weight(info,address);
                LinearLayout actions=row();margin(card,actions,MATCH,48,0,12,0,0);
                weight(actions,action("Directions",TEAL,ON_ACCENT,()->beginRoute(p,true)));
                View gap=new View(this);add(actions,gap,8,1);
                weight(actions,action("Details",PANEL,TEXT,()->showDetails(p)));
                if(previewId!=p.id){
                    previewId=p.id;
                    if(ValueAnimator.areAnimatorsEnabled()&&!getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("reduceMotion",false)){
                        card.setTranslationY(dp(60));card.setAlpha(.75f);
                        card.animate().translationY(0).alpha(1).setDuration(280)
                            .setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
                    }
                }
                }
            }
            }
        }else previewId=Double.NaN;
        if(selected==null)previewId=Double.NaN;
        if(page!=1)return;
        shownResults=list;resultAdapter.notifyDataSetChanged();emptyResults.removeAllViews();
        if(list.isEmpty()){
            String message=placesLoading?"Finding places…":placeError!=null?placeError:
                !map.localZoom()?"Zoom in on the map to find nearby places.":
                !currentQuery()?"Search this area to find places.":"No matching places in this area. Move the map or change your filters.";
            TextView empty=label(message,16,MUTED,false);
            pad(empty,14,16,14,16);bg(empty,SURFACE,12,LINE);add(emptyResults,empty,MATCH,WRAP);
            if(map.localZoom()&&!placesLoading)margin(emptyResults,action("Search this area",TEAL,ON_ACCENT,this::searchThisArea),MATCH,48,0,8,0,0);
        }
    }
    void refresh(){
        if(api==null||!api.configured()||map==null||!map.localZoom())return;
        final int request=++ownerRequest;
        String route=String.format(Locale.US,"places?lat=%.5f&lng=%.5f",map.latitude(),map.longitude());
        api.request(route,null,(o,err)->{
            if(isFinishing()||isDestroyed()||request!=ownerRequest)return;
            if(err!=null){connected=false;render();return;}
            try{
                JSONArray a=o.getJSONArray("places");List<Place> next=new ArrayList<>();
                for(int i=0;i<a.length();i++){
                    JSONObject item=a.getJSONObject(i);if(!item.optBoolean("demo"))next.add(new Place(item));
                }
                double selectedId=selected==null?Double.NaN:selected.id;ownerPlaces=next;
                if(selectedId>0){selected=null;for(Place p:ownerPlaces)if(p.id==selectedId)selected=p;}
                connected=true;render();
            }catch(Exception e){connected=false;render();}
        });
    }
    void showCluster(List<Place> places){
        String[] names=new String[places.size()];
        for(int i=0;i<places.size();i++){
            Place p=places.get(i);names[i]=p.displayName()+"\n"+p.displayAddress();
        }
        new AlertDialog.Builder(this).setTitle(tr("Places at this location"))
            .setItems(names,(d,i)->{
                clearRoute();Place p=places.get(i);map.center(p.lat,p.lng);selected=p;render();
            }).setNegativeButton(tr("Close"),null).show();
    }
    void showDetails(Place p){
        selected=p;expandedPlaceId=p.id;render();
        if(mapPreview!=null&&ValueAnimator.areAnimatorsEnabled()&&
            !getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("reduceMotion",false)){
            View card=mapPreview.getChildAt(0);
            if(card!=null){
                card.setTranslationY(dp(36));card.setAlpha(.8f);
                card.animate().translationY(0).alpha(1).setDuration(260)
                    .setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
            }
        }
    }
    View expandedPlaceCard(Place p){
        LinearLayout sheet=column();bg(sheet,SURFACE,26,LINE);sheet.setElevation(dp(8));
        FrameLayout grip=new FrameLayout(this);add(sheet,grip,MATCH,28);
        View handle=new View(this);bg(handle,LINE,4,0);
        grip.addView(handle,new FrameLayout.LayoutParams(dp(38),dp(4),Gravity.CENTER));
        Runnable collapse=()->{expandedPlaceId=Double.NaN;render();};
        grip.setContentDescription(tr("Collapse details"));grip.setOnClickListener(v->collapse.run());
        grip.setOnTouchListener(new View.OnTouchListener(){
            float start;boolean moved;
            public boolean onTouch(View v,android.view.MotionEvent e){
                switch(e.getActionMasked()){
                    case android.view.MotionEvent.ACTION_DOWN:start=e.getRawY();moved=false;return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        float delta=Math.max(0,e.getRawY()-start);
                        moved|=delta>dp(8);sheet.setTranslationY(delta);return true;
                    case android.view.MotionEvent.ACTION_UP:
                        if(!moved){v.performClick();return true;}
                    case android.view.MotionEvent.ACTION_CANCEL:
                        if(sheet.getTranslationY()>dp(65)){collapse.run();return true;}
                        sheet.animate().translationY(0).setDuration(180).start();return true;
                }
                return true;
            }
        });
        ScrollView sc=new ScrollView(this){
            @Override protected void onMeasure(int width,int height){
                int cap=(int)(mapFrame.getHeight()*.56f);
                super.onMeasure(width,View.MeasureSpec.makeMeasureSpec(Math.max(dp(160),cap),View.MeasureSpec.AT_MOST));
            }
        };
        LinearLayout body=column();pad(body,18,0,18,14);sc.addView(body);add(sheet,sc,MATCH,WRAP);
        LinearLayout heading=row();add(body,heading,MATCH,WRAP);
        weight(heading,display(p.displayName(),24));
        Glyph close=glyph("close",MUTED);close.setContentDescription(tr("Close"));
        clickable(close,PANEL,22,0,()->{selected=null;expandedPlaceId=Double.NaN;render();});add(heading,close,44,44);
        TextView status=label(p.statusLabel()+"  ·  "+p.age(),14,statusColor(p),true);
        pad(status,10,7,10,7);bg(status,PANEL,12,0);margin(body,status,WRAP,WRAP,0,8,0,0);
        margin(body,label(p.displayAddress(),16,MUTED,false),MATCH,WRAP,0,12,0,0);
        if(p.osm){
            margin(body,display("Opening hours",19),MATCH,WRAP,0,16,0,5);
            add(body,label(HoursDisplay.format(p.hoursText),16,MUTED,false),MATCH,WRAP);
            margin(body,label("Open status has not been confirmed by the owner.",14,MUTED,false),MATCH,WRAP,0,10,0,0);
        }else{
            margin(body,display("Weekly opening hours",19),MATCH,WRAP,0,16,0,5);
            for(int i=0;i<7;i++){
                JSONObject h=p.hours.optJSONObject(i);if(h==null)continue;
                String open=h.optString("open"),closeTime=h.optString("close");
                String time=h.optBoolean("closed")?tr("Closed"):open.equals(closeTime)?tr("24 hours"):open+" – "+closeTime+(closeTime.compareTo(open)<0?tr(" (+1 day)"):"");
                LinearLayout line=row();pad(line,0,7,0,7);weight(line,label(Place.DAYS[i],15,MUTED,false));
                add(line,label(time,15,TEXT,true),WRAP,WRAP);add(body,line,MATCH,WRAP);
            }
        }
        if(p.osm&&!p.osmLink.isEmpty())margin(body,action("View on OpenStreetMap",PANEL,TEXT,()->openLink(p.osmLink)),MATCH,46,0,10,0,0);
        if(!p.phone.isEmpty())margin(body,action("Call",PANEL,TEXT,()->dialPlace(p)),MATCH,46,0,8,0,0);
        if(p.website.startsWith("https://")||p.website.startsWith("http://"))
            margin(body,action("Website",PANEL,TEXT,()->openLink(p.website)),MATCH,46,0,8,0,0);
        LinearLayout actions=row();pad(actions,18,4,18,16);add(sheet,actions,MATCH,WRAP);
        weight(actions,action("Walk",PANEL,TEXT,()->beginRoute(p,true)));
        View gap=new View(this);add(actions,gap,8,1);
        weight(actions,action("Drive",TEAL,ON_ACCENT,()->beginRoute(p,false)));
        return sheet;
    }
    void clearRoute(){
        if(routes!=null)routes.cancel();routeTarget=null;pendingRoute=null;
        routeResult=null;routeProgress=null;guidanceSnapshot=null;
        guiding=false;following=false;
        if(guidanceBanner!=null)guidanceBanner.setVisibility(View.GONE);
        for(View v:browseOverlays)v.setVisibility(View.VISIBLE);
        if(map!=null)map.clearRoute();if(routePanel!=null)routePanel.setVisibility(View.GONE);
    }
    void beginRoute(Place p,boolean walking){
        if(!routes.configured()){
            new AlertDialog.Builder(this).setTitle(tr(walking?"Walking":"Driving"))
                .setMessage(tr("The routing service is unavailable.")).setPositiveButton(tr("Close"),null).show();
            return;
        }
        if(!hasLocation){pendingRoute=p;pendingWalking=walking;requestLocation(false);return;}
        if(!routeConsent){
            new AlertDialog.Builder(this).setTitle(tr("Enable in-app directions"))
                .setMessage(tr("To calculate directions, Nearli sends your current location and the destination to this routing service.")+"\n\n"+routes.host())
                .setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Allow directions"),(d,w)->{
                    routeConsent=true;beginRoute(p,walking);
                }).show();
            return;
        }
        clearRoute();routeTarget=p;routeWalking=walking;selected=null;showPage(0);
        renderRoutePanel(tr("Finding route…"),false);render();
        routes.request(userLat,userLng,p.lat,p.lng,walking,result->{
            if(routeTarget!=p)return;
            if(result==null){renderRoutePanel(tr("Route unavailable. Check your connection and retry."),true);return;}
            routeResult=result;routeProgress=new RouteProgress(result);
            long minutes=Math.max(1,Math.round(result.seconds/60));
            String summary=Words.number(result.kilometers,1)+(Words.arabic?" كم":" km")+"  ·  "+
                Words.number(minutes,0)+(Words.arabic?" دقيقة":" min");
            renderRoutePanel(summary,false);map.showRoute(result.points);
        });
    }
    void renderRoutePanel(String detail,boolean error){
        if(routePanel==null||routeTarget==null)return;
        routePanel.removeAllViews();routePanel.setVisibility(View.VISIBLE);
        if(guiding&&routeResult!=null&&guidanceSnapshot!=null){renderGuidance();return;}
        LinearLayout head=row();add(routePanel,head,MATCH,WRAP);
        weight(head,label(routeTarget.displayName(),18,TEXT,true));
        add(head,action("Clear route",PANEL,TEXT,()->{clearRoute();render();}),WRAP,44);
        margin(routePanel,label(tr(routeWalking?"Walking":"Driving")+"  ·  "+detail,15,MUTED,false),MATCH,WRAP,0,5,0,0);
        LinearLayout actions=row();margin(routePanel,actions,MATCH,WRAP,0,8,0,0);
        Place target=routeTarget;
        if(error){
            weight(actions,action("Retry",PANEL,TEXT,()->beginRoute(target,routeWalking)));
        }else{
            weight(actions,action("Walk",routeWalking?TEAL:PANEL,routeWalking?ON_ACCENT:TEXT,()->beginRoute(target,true)));
            View gap=new View(this);add(actions,gap,6,1);
            weight(actions,action("Drive",!routeWalking?TEAL:PANEL,!routeWalking?ON_ACCENT:TEXT,()->beginRoute(target,false)));
            if(routeResult!=null&&!routeResult.steps.isEmpty()){
                if(Words.arabic)margin(routePanel,label("Route instructions are provided in English.",13,MUTED,false),MATCH,WRAP,0,6,0,0);
                margin(routePanel,action("View steps",PANEL,TEXT,this::showRouteSteps),MATCH,46,0,7,0,0);
                margin(routePanel,action("Start guidance",TEAL,ON_ACCENT,this::startGuidance),MATCH,48,0,6,0,0);
            }
        }
    }
    void showRouteSteps(){
        if(routeResult==null)return;
        String[] items=new String[routeResult.steps.size()];
        for(int i=0;i<items.length;i++)items[i]=(i+1)+". "+routeResult.steps.get(i).instruction;
        new AlertDialog.Builder(this).setTitle(tr("Route steps")).setItems(items,null)
            .setPositiveButton(tr("Close"),null).show();
    }
    void startGuidance(){
        if(routeResult==null||routeResult.steps.isEmpty()||!hasLocation)return;
        if(latestLocation==null||!latestLocation.hasAccuracy()||latestLocation.getAccuracy()>100){
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
                new AlertDialog.Builder(this).setTitle(tr("Location permission"))
                    .setMessage(tr("A more precise location is needed for live guidance."))
                    .setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Android settings"),(d,w)->{
                        android.content.Intent i=new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:"+getPackageName()));startActivity(i);
                    }).show();
            }else{message("A more precise location is needed for live guidance.");requestLocation(false);}
            return;
        }
        guiding=true;following=true;lastGuidanceUpdate=0;
        for(View v:browseOverlays)v.setVisibility(View.GONE);
        map.focus(userLat,userLng,16);updateGuidance();
    }
    void updateGuidance(){
        if(!guiding||routeProgress==null||latestLocation==null)return;
        RouteProgress.Snapshot previous=guidanceSnapshot;
        guidanceSnapshot=routeProgress.update(userLat,userLng,latestLocation.hasAccuracy()?latestLocation.getAccuracy():1000,routeWalking);
        long now=android.os.SystemClock.elapsedRealtime();
        if(previous==null||previous.step!=guidanceSnapshot.step||previous.offRoute!=guidanceSnapshot.offRoute||
            previous.arrived!=guidanceSnapshot.arrived||now-lastGuidanceUpdate>2000){
            lastGuidanceUpdate=now;renderRoutePanel("",false);
            if(following&&page==0&&!guidanceSnapshot.offRoute&&!guidanceSnapshot.arrived)map.center(userLat,userLng);
        }
    }
    void renderGuidance(){
        RouteProgress.Snapshot s=guidanceSnapshot;
        if(s==null||routeResult==null||routeTarget==null)return;
        Place target=routeTarget;
        boolean uncertain=latestLocation==null||!latestLocation.hasAccuracy()||latestLocation.getAccuracy()>100;
        String instruction=uncertain?tr("Waiting for a precise location"):s.arrived?tr("Destination reached"):s.offRoute?tr("You may be off the route"):
            routeResult.steps.get(s.step).instruction;
        String detail=s.arrived?target.displayName():s.offRoute?tr("Recalculate from your location"):
            (s.metersToStep<20?tr("Now"):Words.number(Math.round(s.metersToStep/10)*10,0)+(Words.arabic?" م":" m"));
        guidanceBanner.removeAllViews();guidanceBanner.setVisibility(View.VISIBLE);
        String symbol=routeWalking?"walk":"drive";
        if(!uncertain&&!s.arrived&&!s.offRoute){
            int type=routeResult.steps.get(s.step).type;
            switch(type){
                case 9:case 10:case 11:case 18:case 20:case 23:case 37:symbol="turnRight";break;
                case 14:case 15:case 16:case 19:case 21:case 24:case 38:symbol="turnLeft";break;
                case 4:case 5:case 6:symbol="pin";break;
                default:symbol="straight";
            }
        }
        add(guidanceBanner,glyph(symbol,ON_ACCENT),36,36);
        LinearLayout bannerText=column();pad(bannerText,12,0,0,0);weight(guidanceBanner,bannerText);
        add(bannerText,label(instruction,20,ON_ACCENT,true),MATCH,WRAP);
        margin(bannerText,label(detail,15,ON_ACCENT,false),MATCH,WRAP,0,3,0,0);
        add(routePanel,label(target.displayName(),18,TEXT,true),MATCH,WRAP);
        margin(routePanel,label(routeWalking?"Walking":"Driving",15,MUTED,false),MATCH,WRAP,0,3,0,0);
        LinearLayout actions=row();margin(routePanel,actions,MATCH,46,0,8,0,0);
        if(!uncertain&&s.offRoute)weight(actions,action("Reroute",TEAL,ON_ACCENT,()->beginRoute(target,routeWalking)));
        else if(!s.arrived)weight(actions,action(following?"View steps":"Recenter",PANEL,TEXT,()->{
            if(following)showRouteSteps();else{following=true;map.focus(userLat,userLng,16);renderRoutePanel("",false);}
        }));
        View gap=new View(this);add(actions,gap,6,1);
        weight(actions,action("End guidance",PANEL,TEXT,()->{clearRoute();render();}));
    }
    void message(String s){Toast.makeText(this,tr(s),Toast.LENGTH_LONG).show();}
    boolean hasLocationPermission(){
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    void locationIntro(){
        if(isFinishing()||isDestroyed()||hasLocationPermission())return;
        getSharedPreferences("nearli",MODE_PRIVATE).edit().putBoolean("locationIntroShown",true).apply();
        new AlertDialog.Builder(this).setTitle(tr("Find places near you"))
            .setMessage(tr("Use your location to center the map and find nearby places. Nearby searches send the map area to the place data service. You can also browse the map manually."))
            .setNegativeButton(tr("Browse map"),null).setPositiveButton(tr("Use my location"),(d,w)->requestLocation(false)).show();
    }
    void requestLocation(boolean shop){
        locationForShop=shop;
        if(shop&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            if(getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("shopLocationAsked",false)&&
                !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)){
                new AlertDialog.Builder(this).setTitle(tr("Precise location required"))
                    .setMessage(tr("Enable precise location for Nearli in Android settings to place your shop accurately."))
                    .setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Android settings"),(d,w)->
                        startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:"+getPackageName())))).show();return;
            }
            getSharedPreferences("nearli",MODE_PRIVATE).edit().putBoolean("shopLocationAsked",true).apply();
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},41);return;
        }
        if(!hasLocationPermission()){
            if(getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("locationAsked",false) &&
                !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)){
                pendingRoute=null;
                new AlertDialog.Builder(this).setTitle(tr("Location permission"))
                    .setMessage(tr("Allow location for Nearli in Android settings, or move the map manually."))
                    .setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Android settings"),(d,w)->{
                        android.content.Intent i=new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:"+getPackageName()));startActivity(i);
                    }).show();return;
            }
            getSharedPreferences("nearli",MODE_PRIVATE).edit().putBoolean("locationAsked",true).apply();
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},41);return;
        }
        locate(false);
    }
    void stopLocation(){
        LocationManager lm=(LocationManager)getSystemService(Context.LOCATION_SERVICE);
        if(activeLocation!=null){try{lm.removeUpdates(activeLocation);}catch(Exception ignored){}activeLocation=null;}
        if(locationTimeout!=null){handler.removeCallbacks(locationTimeout);locationTimeout=null;}
    }
    void locate(boolean automatic){
        stopLocation();
        LocationManager lm=(LocationManager)getSystemService(Context.LOCATION_SERVICE);
        final boolean forShop=!automatic&&locationForShop;
        final boolean precise=checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        final Location[] best={null};
        try{
            LocationListener listener=new LocationListener(){
                public void onLocationChanged(Location l){
                    if(activeLocation!=this)return;
                    if(best[0]==null||l.getAccuracy()<best[0].getAccuracy())best[0]=l;
                    if(!precise||!l.hasAccuracy()||l.getAccuracy()<=(forShop?100:5000))finishLocation(l,forShop,automatic);
                }
                public void onStatusChanged(String p,int s,Bundle b){} public void onProviderEnabled(String p){} public void onProviderDisabled(String p){}
            };
            activeLocation=listener;int count=0;
            for(String provider:new String[]{LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER}){
                try{
                    if(!lm.isProviderEnabled(provider)||(provider.equals(LocationManager.GPS_PROVIDER)&&!precise))continue;
                    Location last=lm.getLastKnownLocation(provider);
                    if(last!=null){
                        long age=android.os.SystemClock.elapsedRealtimeNanos()-last.getElapsedRealtimeNanos();
                        if(age>=0&&age<(forShop?15000000000L:120000000000L)&&(best[0]==null||last.getAccuracy()<best[0].getAccuracy()))best[0]=last;
                        if(age>=0&&age<15000000000L&&last.hasAccuracy()&&(!precise||last.getAccuracy()<=(forShop?100:5000))){
                            finishLocation(last,forShop,automatic);return;
                        }
                    }
                    lm.requestLocationUpdates(provider,1000,0,listener,android.os.Looper.getMainLooper());count++;
                }catch(Exception ignored){}
            }
            if(count==0){locationFailed(forShop,automatic);return;}
            locationTimeout=()->{
                if(activeLocation==null)return;
                if(best[0]!=null)finishLocation(best[0],forShop,automatic);
                else locationFailed(forShop,automatic);
            };
            handler.postDelayed(locationTimeout,20000);
            if(!automatic)message("Finding your location…");
        }catch(Exception e){locationFailed(forShop,automatic);}
    }
    void finishLocation(Location l,boolean forShop,boolean automatic){
        stopLocation();
        if(isFinishing()||isDestroyed())return;
        if(forShop&&draft!=null){
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED||
                !l.hasAccuracy()||l.getAccuracy()>100){
                message("Could not get a precise location. Try again outdoors.");showShopForm();return;
            }
            setDraftLocation(l.getLatitude(),l.getLongitude());showShopForm();return;
        }
        hasLocation=true;locationUnavailable=false;latestLocation=l;userLat=l.getLatitude();userLng=l.getLongitude();
        awaitingPrecise=l.hasAccuracy()&&l.getAccuracy()>100;
        map.setUserLocation(userLat,userLng,l.hasAccuracy()?l.getAccuracy():1000);
        startTracking();
        if(!automatic||(!cameraTouched&&page==0)){
            selected=null;cameraTouched=false;locationCentered=true;if(!automatic)showPage(0);
            map.focus(userLat,userLng,l.hasAccuracy()&&l.getAccuracy()>1000?14:15);
        }else render();
        if(pendingRoute!=null){
            Place target=pendingRoute;boolean walking=pendingWalking;pendingRoute=null;beginRoute(target,walking);
        }
    }
    void stopTracking(){
        if(trackingLocation!=null){
            try{((LocationManager)getSystemService(Context.LOCATION_SERVICE)).removeUpdates(trackingLocation);}catch(Exception ignored){}
            trackingLocation=null;
        }
    }
    void startTracking(){
        if(!resumed||!hasLocation||!hasLocationPermission()||trackingLocation!=null)return;
        LocationManager lm=(LocationManager)getSystemService(Context.LOCATION_SERVICE);
        boolean precise=checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        LocationListener listener=new LocationListener(){
            public void onLocationChanged(Location l){
                if(trackingLocation!=this||!resumed)return;
                if(latestLocation!=null&&l.getElapsedRealtimeNanos()<=latestLocation.getElapsedRealtimeNanos())return;
                double moved=Place.distance(userLat,userLng,l.getLatitude(),l.getLongitude());
                latestLocation=l;userLat=l.getLatitude();userLng=l.getLongitude();
                map.setUserLocation(userLat,userLng,l.hasAccuracy()?l.getAccuracy():1000);
                if(guiding)updateGuidance();
                if(awaitingPrecise&&l.hasAccuracy()&&l.getAccuracy()<=100){
                    awaitingPrecise=false;
                    if(!cameraTouched&&page==0)map.focus(userLat,userLng,15);
                }
                if(moved>=.05&&(page==1||selected!=null))render();
            }
            public void onStatusChanged(String p,int s,Bundle b){} public void onProviderEnabled(String p){} public void onProviderDisabled(String p){}
        };
        trackingLocation=listener;int count=0;
        for(String provider:new String[]{LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER}){
            try{
                if(!lm.isProviderEnabled(provider)||(provider.equals(LocationManager.GPS_PROVIDER)&&!precise))continue;
                lm.requestLocationUpdates(provider,5000,10,listener,android.os.Looper.getMainLooper());count++;
            }catch(Exception ignored){}
        }
        if(count==0)trackingLocation=null;
    }
    void locationFailed(boolean forShop,boolean automatic){
        stopLocation();pendingRoute=null;if(isFinishing()||isDestroyed())return;
        if(!forShop){locationUnavailable=true;render();}
        if(forShop&&draft!=null){message("Could not get a precise location. Try again outdoors.");showShopForm();}
        else if(!automatic){
            new AlertDialog.Builder(this).setTitle(tr("Location unavailable"))
                .setMessage(tr("Check that device location is turned on, or move the map manually."))
                .setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Location settings"),(d,w)->
                    startActivity(new android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))).show();
        }
    }
    void scrollToMap(){showPage(0);}
    @Override public void onBackPressed(){
        if(picking){finishPick(HOME_LAT,HOME_LNG,false);return;}
        if(page!=0){showPage(0);return;}
        if(routeTarget!=null){clearRoute();render();return;}
        if(selected!=null&&selected.id==expandedPlaceId){expandedPlaceId=Double.NaN;render();return;}
        if(selected!=null){selected=null;render();return;}
        if(exploreSheet!=null&&exploreSheet.expanded){exploreSheet.setExpanded(false,true);return;}
        super.onBackPressed();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==41){
            if(locationForShop&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
                message("Precise location required");if(draft!=null)showShopForm();
            }else if(hasLocationPermission())locate(false);
            else {pendingRoute=null;message("Location permission was declined.");if(locationForShop && draft!=null)showShopForm();}
        } else if(code==42){
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                message("Notifications are disabled. You can confirm status in the owner workspace.");
            else {ReminderReceiver.enable(this);message("Shop reminders are enabled.");}
        }
    }
    EditText field(LinearLayout body,String title,String value,int type){
        margin(body,label(title,15,MUTED,true),MATCH,WRAP,0,12,0,6);
        EditText e=new EditText(this);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setTextSize(17);e.setSingleLine(true);
        e.setInputType(type);e.setText(value);bg(e,SURFACE,12,LINE);pad(e,12,9,12,9);add(body,e,MATCH,52);return e;
    }
    LinearLayout dialogBody(){LinearLayout b=column();pad(b,18,8,18,15);return b;}
    JSONObject json(String... pairs){
        JSONObject o=new JSONObject();try{for(int i=0;i<pairs.length;i+=2)o.put(pairs[i],pairs[i+1]);}catch(Exception ignored){}return o;
    }
    void ownerEntry(){
        if(!api.configured()){
            if(!localOwner()){createLocalOwner();return;}
            String saved=getSharedPreferences("nearli",MODE_PRIVATE).getString("localShop","");
            if(saved.isEmpty()){newDraft();showShopForm();return;}
            try{ownerDashboard(new Place(new JSONObject(saved)));}catch(Exception e){newDraft();showShopForm();}
            return;
        }
        if(!api.signedIn()){auth(false);return;}
        api.request("me",null,(o,err)->{
            if(err!=null){message("Could not load your shop.");return;}
            if(o.isNull("owner")){auth(false);return;}
            if(o.isNull("shop")){
                String local=getSharedPreferences("nearli",MODE_PRIVATE).getString("localShop","");
                try{draft=new JSONObject(local);}catch(Exception e){newDraft();}
                showShopForm();return;
            }
            try{Place p=new Place(o.getJSONObject("shop"));ReminderReceiver.confirmed(this,p.confirmed);ownerDashboard(p);}catch(Exception e){message("Could not load your shop.");}
        });
    }
    boolean localOwner(){return getSharedPreferences("nearli",MODE_PRIVATE).getBoolean("localOwner",false);}
    void createLocalOwner(){
        LinearLayout body=dialogBody();
        add(body,label("Create your owner profile on this device. Shared publishing requires a hosted Nearli service.",15,MUTED,false),MATCH,WRAP);
        EditText email=field(body,"Email address","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        TextView error=label("",14,RED,false);margin(body,error,MATCH,WRAP,0,8,0,0);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(tr("Create account")).setView(body)
            .setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Create account"),null).create();
        dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=email.getText().toString().trim();
            if(!android.util.Patterns.EMAIL_ADDRESS.matcher(value).matches()){error.setText(tr("Enter a valid email address."));return;}
            getSharedPreferences("nearli",MODE_PRIVATE).edit().putBoolean("localOwner",true).putString("localEmail",value).apply();
            dialog.dismiss();newDraft();showShopForm();
        });
    }
    void loadLocalShop(){
        String saved=getSharedPreferences("nearli",MODE_PRIVATE).getString("localShop","");
        if(saved.isEmpty())return;
        try{ownerPlaces.add(new Place(new JSONObject(saved)));}catch(Exception ignored){}
    }
    void saveLocalShop(){
        try{
            JSONObject shop=new JSONObject(draft.toString());
            shop.put("id",9000000000000L);shop.put("confirmed",System.currentTimeMillis()/1000.0);
            getSharedPreferences("nearli",MODE_PRIVATE).edit().putString("localShop",shop.toString()).apply();
            ownerPlaces.clear();ownerPlaces.add(new Place(shop));
            ReminderReceiver.confirmed(this,System.currentTimeMillis()/1000.0);
            map.center(shop.getDouble("lat"),shop.getDouble("lng"));category=categoryIndex(shop.optString("category"));
            renderChips();render();message("Shop saved on this device.");
            if(!ReminderReceiver.enabled(this))enableReminders();
        }catch(Exception e){message("Could not save your changes.");}
    }
    int categoryIndex(String name){for(int i=0;i<Place.KEYS.length;i++)if(Place.KEYS[i].equals(name))return i;return 0;}
    void auth(boolean register){
        Dialog dialog=new Dialog(this);
        LinearLayout body=column();pad(body,22,22,22,20);bg(body,SURFACE,24,LINE);
        LinearLayout top=row();add(body,top,MATCH,WRAP);
        Glyph mark=glyph("brand",TEXT);bg(mark,TEAL,14,0);add(top,mark,44,44);
        TextView brand=display("Nearli",22);pad(brand,9,0,0,0);weight(top,brand);
        TextView close=action("Close",PANEL,TEXT,dialog::dismiss);add(top,close,WRAP,48);
        margin(body,display(register?"Create account":"Shop owner sign in",27),MATCH,WRAP,0,19,0,5);
        add(body,label(register?"Create your owner account":"Manage your shop and its live status.",16,MUTED,false),MATCH,WRAP);
        LinearLayout tabs=row();bg(tabs,PANEL,14,LINE);pad(tabs,4,4,4,4);margin(body,tabs,MATCH,56,0,17,0,5);
        weight(tabs,action("Sign in",!register?TEAL:PANEL,!register?ON_ACCENT:TEXT,()->{if(register){dialog.dismiss();auth(false);}}));
        weight(tabs,action("Create account",register?TEAL:PANEL,register?ON_ACCENT:TEXT,()->{if(!register){dialog.dismiss();auth(true);}}));
        EditText email=field(body,"Email address","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText pass=field(body,"Password","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        email.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);pass.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        TextView error=label("",14,RED,false);margin(body,error,MATCH,WRAP,0,8,0,0);
        TextView submit=action(register?"Create account":"Sign in",TEAL,ON_ACCENT,()->{});margin(body,submit,MATCH,52,0,8,0,0);
        ScrollView sc=new ScrollView(this);sc.setFillViewport(false);sc.addView(body);sc.setBackgroundColor(Color.TRANSPARENT);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);dialog.setContentView(sc);
        android.view.Window win=dialog.getWindow();win.setBackgroundDrawableResource(android.R.color.transparent);
        int width=Math.min(getResources().getDisplayMetrics().widthPixels-dp(30),dp(460));
        win.setLayout(width,android.view.ViewGroup.LayoutParams.WRAP_CONTENT);win.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();win.setLayout(width,android.view.ViewGroup.LayoutParams.WRAP_CONTENT);enter(body,0);
        submit.setOnClickListener(v->{
            String em=email.getText().toString().trim(),pw=pass.getText().toString();
            if(!android.util.Patterns.EMAIL_ADDRESS.matcher(em).matches()||pw.length()<8){error.setText(tr("Enter a valid email and at least 8 password characters."));return;}
            v.setEnabled(false);api.request(register?"register":"login",json("email",em,"password",pw),(o,err)->{
                v.setEnabled(true);if(err!=null){error.setText(tr(err));return;}
                dialog.dismiss();ReminderReceiver.schedule(this);ownerEntry();
            });
        });
    }
    void connectionSettings(){
        LinearLayout b=dialogBody();add(b,label("Enter the address of the Nearli server. The Android emulator can use 10.0.2.2.",14,MUTED,false),MATCH,WRAP);
        EditText e=field(b,"Server address",api.base(),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        TextView error=label("",13,RED,false);margin(b,error,MATCH,WRAP,0,8,0,0);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(tr("Connection settings")).setView(b).setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Save"),null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String s=e.getText().toString().trim().replaceAll("/+$","");
            android.net.Uri u=android.net.Uri.parse(s);
            if(!("http".equals(u.getScheme())||"https".equals(u.getScheme()))||u.getHost()==null||u.getQuery()!=null||u.getFragment()!=null){error.setText(tr("Enter an HTTP or HTTPS server address."));return;}
            ReminderReceiver.cancel(this);api.setBase(s);d.dismiss();connected=false;refresh();message("Server address saved.");
        });
    }
    void ownerDashboard(Place p){
        LinearLayout b=dialogBody();
        margin(b,label("Shop information",15,ACCENT,true),MATCH,WRAP,0,0,0,6);
        LinearLayout info=column();bg(info,PANEL,16,0);pad(info,14,12,14,12);add(b,info,MATCH,WRAP);
        add(info,display(p.name,21),MATCH,WRAP);
        margin(info,label(Place.LABELS[categoryIndex(p.category)],14,MUTED,false),MATCH,WRAP,0,4,0,0);
        TextView edit=action("Edit shop and hours",SURFACE,TEXT,()->{});margin(info,edit,MATCH,46,0,10,0,0);
        margin(b,label("Shop status",15,ACCENT,true),MATCH,WRAP,0,18,0,6);
        LinearLayout status=row();bg(status,PANEL,16,0);pad(status,14,10,14,10);add(b,status,MATCH,WRAP);
        LinearLayout statusText=column();weight(status,statusText);
        add(statusText,label(p.statusLabel()+"  ·  "+p.age(),16,statusColor(p),true),MATCH,WRAP);
        Switch statusSwitch=new Switch(this);statusSwitch.setContentDescription(tr("Open now"));
        statusSwitch.setChecked("open".equals(p.status));add(status,statusSwitch,WRAP,48);
        margin(b,label("Confirm your status every 2 hours. After 3 hours it becomes unconfirmed.",14,MUTED,false),MATCH,WRAP,0,8,0,0);
        TextView confirm=action("Confirm status",TEAL,ON_ACCENT,()->{});margin(b,confirm,MATCH,46,0,8,0,0);
        TextView reminder=action("Enable reminders",SURFACE,TEXT,this::enableReminders);margin(b,reminder,MATCH,46,0,8,0,0);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(tr("Owner workspace")).setView(b)
            .setNegativeButton(tr("Close"),null);
        if(api.configured())builder.setNeutralButton(tr("Sign out"),(d,w)->signOut());
        else {
            TextView note=label("This shop is saved on this device.",14,MUTED,false);
            pad(note,0,8,0,0);b.addView(note,0,new LinearLayout.LayoutParams(MATCH,WRAP));
        }
        AlertDialog dialog=builder.create();dialog.show();
        edit.setOnClickListener(v->{dialog.dismiss();draft=placeDraft(p);showShopForm();});
        confirm.setOnClickListener(v->{dialog.dismiss();confirmStatus(statusSwitch.isChecked()?"open":"closed");});
        statusSwitch.setOnCheckedChangeListener((button,checked)->{dialog.dismiss();confirmStatus(checked?"open":"closed");});
    }
    void confirmStatus(String status){
        if(!api.configured()&&localOwner()){
            try{
                String saved=getSharedPreferences("nearli",MODE_PRIVATE).getString("localShop","");
                draft=new JSONObject(saved);draft.put("status",status);saveLocalShop();ownerEntry();
            }catch(Exception e){message("Could not save your changes.");}return;
        }
        api.request("status",json("status",status),(o,err)->{if(err!=null){message(err);return;}ReminderReceiver.confirmed(this,System.currentTimeMillis()/1000.0);refresh();message("Shop status confirmed.");ownerEntry();});
    }
    void signOut(){
        api.request("logout",new JSONObject(),(o,err)->{if(err!=null){message(err);return;}ReminderReceiver.cancel(this);message("Signed out.");});
    }
    void enableReminders(){
        if(!api.signedIn()&&!localOwner()){ownerEntry();return;}
        boolean enabled=ReminderReceiver.enabled(this);
        new AlertDialog.Builder(this).setTitle(tr("Shop status reminders"))
            .setMessage(tr("Get a reminder every two hours to confirm whether your shop is open or closed."))
            .setNegativeButton(tr("Cancel"),null).setPositiveButton(tr(enabled?"Disable reminders":"Enable reminders"),(d,w)->{
                if(enabled){ReminderReceiver.disable(this);message("Reminders disabled.");return;}
                if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},42);
                else {ReminderReceiver.enable(this);message("Shop reminders are enabled.");}
            }).show();
    }
    JSONObject placeDraft(Place p){
        try{return new JSONObject().put("name",p.name).put("address",p.address).put("category",p.category).put("lat",p.lat)
            .put("lng",p.lng).put("status",p.status).put("hours",new JSONArray(p.hours.toString()));}
        catch(Exception e){return new JSONObject();}
    }
    void newDraft(){
        try{
            draft=json("name","","address","","category","markets","status","closed");
            draft.put("lat",JSONObject.NULL);
            draft.put("lng",JSONObject.NULL);
            draft.put("hours",Place.defaultHours("08:00","23:00"));
        }catch(Exception ignored){}
    }
    private AlertDialog editorDialog;
    private boolean animateLocationTick;
    private EditText nameField;
    private Spinner categoryField;
    private EditText[] opens,closes;
    private Switch[] closedDays;
    Spinner spinner(String[] options,int selected){
        String[] translated=new String[options.length];for(int i=0;i<options.length;i++)translated[i]=tr(options[i]);
        Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,translated);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(selected);bg(s,SURFACE,9,LINE);return s;
    }
    void showShopForm(){
        if(draft==null)newDraft();
        LinearLayout b=dialogBody();
        nameField=field(b,"Shop name",draft.optString("name"),InputType.TYPE_CLASS_TEXT);
        margin(b,label("Category",13,MUTED,true),MATCH,WRAP,0,12,0,5);
        int ci=0;for(int i=0;i<Place.KEYS.length;i++)if(Place.KEYS[i].equals(draft.optString("category")))ci=i;
        categoryField=spinner(Place.LABELS,ci);add(b,categoryField,MATCH,46);
        LinearLayout loc=row();bg(loc,PANEL,16,0);pad(loc,12,8,12,8);margin(b,loc,MATCH,WRAP,0,14,0,0);
        boolean located=!draft.isNull("lat")&&!draft.isNull("lng");
        Glyph locationIcon=glyph(located?"check":"locate",located?GREEN:ACCENT);add(loc,locationIcon,30,30);
        LinearLayout locationText=column();pad(locationText,9,0,0,0);weight(loc,locationText);
        add(locationText,label(located?"Location confirmed":"Shop location",16,TEXT,true),MATCH,WRAP);
        if(located&&animateLocationTick){
            animateLocationTick=false;locationIcon.setScaleX(.45f);locationIcon.setScaleY(.45f);
            locationIcon.animate().scaleX(1).scaleY(1).setDuration(320)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start();
        }
        margin(b,action("Location access",PANEL,TEXT,()->{
            if(!captureDraft(true)){message("Enter a shop name first.");return;}editorDialog.dismiss();requestLocation(true);
        }),MATCH,48,0,6,0,0);
        margin(b,label("Weekly opening hours",18,TEXT,true),MATCH,WRAP,0,16,0,4);
        add(b,label("Equal times mean 24 hours. Closing earlier means the next day.",12,MUTED,false),MATCH,WRAP);
        opens=new EditText[7];closes=new EditText[7];closedDays=new Switch[7];JSONArray hours=draft.optJSONArray("hours");
        for(int i=0;i<7;i++){
            JSONObject h=hours==null?null:hours.optJSONObject(i);LinearLayout panel=column();bg(panel,SURFACE,16,LINE);pad(panel,12,4,12,10);
            margin(b,panel,MATCH,WRAP,0,8,0,0);LinearLayout day=row();add(panel,day,MATCH,48);
            weight(day,label(Place.DAYS[i],16,TEXT,true));
            opens[i]=timeField(h==null?"08:00":h.optString("open"));closes[i]=timeField(h==null?"23:00":h.optString("close"));
            closedDays[i]=new Switch(this);closedDays[i].setContentDescription(tr(Place.DAYS[i])+" · "+tr("Open now"));
            closedDays[i].setChecked(h==null||!h.optBoolean("closed"));add(day,closedDays[i],WRAP,48);
            LinearLayout times=row();add(panel,times,MATCH,WRAP);
            times.setVisibility(closedDays[i].isChecked()?View.VISIBLE:View.GONE);
            closedDays[i].setOnCheckedChangeListener((button,checked)->times.setVisibility(checked?View.VISIBLE:View.GONE));
            LinearLayout start=column(),end=column();weight(times,start);weight(times,end);
            add(start,label("Opens at",13,MUTED,false),MATCH,WRAP);add(start,opens[i],MATCH,48);
            add(end,label("Closes at",13,MUTED,false),MATCH,WRAP);add(end,closes[i],MATCH,48);
        }
        margin(b,action("Copy first day to all days",PANEL,TEXT,()->{
            String a=opens[0].getText().toString(),z=closes[0].getText().toString();boolean enabled=closedDays[0].isChecked();
            for(int i=1;i<7;i++){opens[i].setText(a);closes[i].setText(z);closedDays[i].setChecked(enabled);}
        }),MATCH,46,0,8,0,0);
        TextView error=label("",13,RED,false);margin(b,error,MATCH,WRAP,0,8,0,0);
        ScrollView sc=new ScrollView(this);sc.addView(b);
        editorDialog=new AlertDialog.Builder(this).setTitle(tr("Shop details")).setView(sc).setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Save shop"),null).create();
        editorDialog.show();
        editorDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!captureDraft()){error.setText(tr("Check the name, address, coordinates and times."));return;}
            if(!api.configured()&&localOwner()){editorDialog.dismiss();saveLocalShop();return;}
            v.setEnabled(false);api.request("shop",draft,(o,err)->{
                v.setEnabled(true);if(err!=null){error.setText(tr(err));return;}
                editorDialog.dismiss();ReminderReceiver.confirmed(this,System.currentTimeMillis()/1000.0);ReminderReceiver.schedule(this);map.center(draft.optDouble("lat"),draft.optDouble("lng"));
                category=categoryField.getSelectedItemPosition();search.setText(tr(""));renderChips();refresh();message("Shop saved.");
                if(!ReminderReceiver.enabled(this))enableReminders();
            });
        });
    }
    EditText timeField(String value){
        EditText t=new EditText(this);t.setSingleLine(true);t.setTextColor(TEXT);t.setTextSize(16);t.setGravity(Gravity.CENTER);
        t.setText(value);t.setFocusable(false);bg(t,PANEL,14,0);pad(t,2,6,2,6);
        t.setOnClickListener(v->{
            int hour=8,minute=0;
            try{String[] parts=t.getText().toString().split(":");hour=Integer.parseInt(parts[0]);minute=Integer.parseInt(parts[1]);}catch(Exception ignored){}
            Dialog dialog=new Dialog(this);LinearLayout sheet=column();pad(sheet,22,18,22,22);bg(sheet,SURFACE,26,0);
            add(sheet,display("Choose time",23),MATCH,WRAP);
            LinearLayout wheels=row();wheels.setGravity(Gravity.CENTER);margin(sheet,wheels,MATCH,WRAP,0,12,0,12);
            NumberPicker hours=new NumberPicker(this),minutes=new NumberPicker(this);
            hours.setMinValue(0);hours.setMaxValue(23);hours.setValue(Math.min(23,Math.max(0,hour)));
            minutes.setMinValue(0);minutes.setMaxValue(59);minutes.setValue(Math.min(59,Math.max(0,minute)));
            NumberPicker.Formatter two=n->String.format(Locale.US,"%02d",n);
            hours.setFormatter(two);minutes.setFormatter(two);hours.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            minutes.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            hours.setContentDescription(tr("Hours"));minutes.setContentDescription(tr("Minutes"));
            add(wheels,hours,72,150);add(wheels,label(":",24,TEXT,true),WRAP,WRAP);add(wheels,minutes,72,150);
            add(sheet,action("Done",TEAL,ON_ACCENT,()->{
                t.setText(String.format(Locale.US,"%02d:%02d",hours.getValue(),minutes.getValue()));dialog.dismiss();
            }),MATCH,50);
            dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);dialog.setContentView(sheet);
            android.view.Window win=dialog.getWindow();win.setBackgroundDrawableResource(android.R.color.transparent);win.setGravity(Gravity.BOTTOM);
            dialog.show();win.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(20),dp(460)),ViewGroup.LayoutParams.WRAP_CONTENT);
        });return t;
    }
    String asciiNumber(String s){
        StringBuilder out=new StringBuilder();
        for(char ch:s.toCharArray()){int n=Character.digit(ch,10);if(n>=0)out.append(n);else if(ch=='٫'||ch==',')out.append('.');else out.append(ch);}
        return out.toString().trim();
    }
    boolean captureDraft(){return captureDraft(false);}
    boolean captureDraft(boolean allowMissingLocation){
        try{
            String name=nameField.getText().toString().trim(),address=draft.optString("address","");
            boolean missing=draft.isNull("lat")||draft.isNull("lng");
            if(missing&&!allowMissingLocation)return false;
            double lat=missing?0:draft.getDouble("lat"),lng=missing?0:draft.getDouble("lng");
            if(name.isEmpty()||name.length()>80||address.length()>160||!Double.isFinite(lat)||!Double.isFinite(lng)||Math.abs(lat)>85||Math.abs(lng)>180)return false;
            JSONArray hours=new JSONArray();
            for(int i=0;i<7;i++){
                String a=opens[i].getText().toString(),b=closes[i].getText().toString();
                if(!a.matches("([01]\\d|2[0-3]):[0-5]\\d")||!b.matches("([01]\\d|2[0-3]):[0-5]\\d"))return false;
                hours.put(new JSONObject().put("open",a).put("close",b).put("closed",!closedDays[i].isChecked()));
            }
            draft=new JSONObject().put("name",name).put("address",address).put("lat",lat).put("lng",lng)
                .put("category",Place.KEYS[categoryField.getSelectedItemPosition()]).put("status",draft.optString("status","closed")).put("hours",hours);
            if(missing){draft.put("lat",JSONObject.NULL);draft.put("lng",JSONObject.NULL);}
            return true;
        }catch(Exception e){return false;}
    }
    void setDraftLocation(double lat,double lng){try{draft.put("lat",lat);draft.put("lng",lng);animateLocationTick=true;}catch(Exception ignored){}}
    void finishPick(double lat,double lng){finishPick(lat,lng,true);}
    void finishPick(double lat,double lng,boolean use){
        if(!picking)return;if(use)setDraftLocation(lat,lng);
        pickingMode(false);showShopForm();
    }
}
