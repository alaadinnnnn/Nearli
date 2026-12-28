package com.nearli.app;

import android.content.Context;
import java.text.NumberFormat;
import java.util.HashMap;
import java.util.Locale;

final class Words {
    static boolean arabic;
    private static final HashMap<String,String> AR=new HashMap<>();
    static void pair(String en,String ar){AR.put(en,ar);}
    static {
        pair("Confirmed open now","مفتوح الآن بتأكيد المالك");pair("Saved places","الأماكن المحفوظة");
        pair("Save place","حفظ المكان");pair("Remove from saved places","إزالة من الأماكن المحفوظة");
        pair("Reviews","التقييمات");pair("No reviews yet","لا توجد تقييمات بعد");pair("Write a review","اكتب تقييمًا");
        pair("Report incorrect information","الإبلاغ عن معلومات غير صحيحة");pair("Add a short description","أضف وصفًا قصيرًا");
        pair("Submit","إرسال");pair("Submitted.","تم الإرسال.");pair("Business photo","صورة المحل");
        pair("Change business photo","تغيير صورة المحل");pair("Customer reports","بلاغات الزبائن");
        pair("Remove business photo","حذف صورة المحل");pair("Remove the business photo?","هل تريد حذف صورة المحل؟");
        pair("No customer reports.","لا توجد بلاغات من الزبائن.");pair("Resolve","حل البلاغ");
        pair("Mark this report as resolved?","هل تريد وضع علامة على البلاغ كمحلول؟");
        pair("Reviews and reports require a connected Nearli service.","تتطلب التقييمات والبلاغات الاتصال بخدمة نيرلي.");
        pair("Loading place feedback…","جارٍ تحميل التقييمات…");
        pair("Special hours","ساعات العمل الاستثنائية");pair("Add date","إضافة تاريخ");pair("Remove","إزالة");
        pair("Shop time zone","المنطقة الزمنية للمحل");pair("Scheduled open","مفتوح حسب الجدول");pair("Scheduled closed","مغلق حسب الجدول");
        pair("Voice navigation","التوجيه الصوتي");pair("Traffic-aware estimate","تقدير يأخذ حركة المرور بالحسبان");
        pair("Voice language is unavailable on this device.","لغة التوجيه الصوتي غير متوفرة على هذا الجهاز.");
        pair("Offline maps","خرائط دون اتصال");pair("Download the current map area","تنزيل منطقة الخريطة الحالية");
        pair("Choose current area","اختر المنطقة الحالية");pair("Remove download","حذف التنزيل");
        pair("Remove the downloaded map from this device?","هل تريد حذف الخريطة المنزلة من هذا الجهاز؟");
        pair("Download this area?","هل تريد تنزيل هذه المنطقة؟");pair("Download","تنزيل");pair("Downloading map…","جارٍ تنزيل الخريطة…");
        pair("This replaces any previous offline area. Keep the app open during the download. Routes and live updates require a connection.",
             "يحل هذا التنزيل محل المنطقة السابقة. أبقِ التطبيق مفتوحًا أثناء التنزيل. تتطلب المسارات والتحديثات المباشرة اتصالًا.");
        pair("Download the visible map area and currently loaded places for offline viewing. Zoom in first. Downloads are limited to 30 MB.",
             "نزّل منطقة الخريطة الظاهرة والأماكن المحمّلة لعرضها دون اتصال. قرّب الخريطة أولًا. الحد الأقصى ٣٠ ميغابايت.");
        pair("Closed","مغلق");pair("Open now","مفتوح الآن");pair("Address","العنوان");pair("Other","أخرى");
        pair("Search Nearli","ابحث في نيرلي");pair("Places","الأماكن");pair("Home","المنزل");
        pair("Work","العمل");pair("Saved","المحفوظة");pair("Save","حفظ");pair("Add","إضافة");
        pair("Find nearby","ابحث بالقرب منك");pair("Recents","الأخيرة");pair("Share","مشاركة");
        pair("Distance","المسافة");pair("Updated by","تحديث بواسطة");pair("Owner","صاحب المحل");
        pair("No photo yet","لا توجد صورة بعد");pair("Go","ابدأ");
        pair("No saved places yet","لا توجد أماكن محفوظة بعد");pair("No recent places yet","لا توجد أماكن حديثة بعد");
        pair("Search nearby","ابحث بالقرب منك");
        pair("Expand or collapse nearby places","توسيع أو طي الأماكن القريبة");
        pair("See all","عرض الكل");
        pair("Expand details","توسيع التفاصيل");pair("Collapse details","طي التفاصيل");
        pair("Choose time","اختر الوقت");pair("Hours","الساعات");pair("Minutes","الدقائق");pair("Done","تم");
        pair("Location access","السماح بالوصول للموقع");pair("Location confirmed","تم تأكيد الموقع");
        pair("Shop location","موقع المحل");pair("Precise location required","يلزم موقع دقيق");
        pair("Enable precise location for Nearli in Android settings to place your shop accurately.","فعّل الموقع الدقيق لنيرلي في إعدادات أندرويد لتحديد موقع محلك بدقة.");
        pair("Could not get a precise location. Try again outdoors.","تعذر تحديد موقع دقيق. حاول مجددًا في مكان مفتوح.");
        pair("Copy first day to all days","نسخ أوقات اليوم الأول إلى جميع الأيام");
        pair("Shop information","معلومات المحل");pair("Shop status","حالة المحل");pair("Confirm status","تأكيد الحالة");
        pair("Details","التفاصيل");
        pair("Expand or collapse categories","توسيع الفئات أو طيها");
        pair("Daylight","نهاري");
        pair("Switch map perspective","تغيير منظور الخريطة");
        pair("Nightfall","ليلي");
        pair("Enable in-app directions","تفعيل الاتجاهات داخل التطبيق");
        pair("To calculate directions, Nearli sends your current location and the destination to this routing service.","لحساب الاتجاهات، يرسل نيرلي موقعك الحالي والوجهة إلى خدمة المسارات هذه.");
        pair("Allow directions","السماح بالاتجاهات");
        pair("The routing service is unavailable.","خدمة المسارات غير متاحة.");
        pair("Route unavailable. Check your connection and retry.","المسار غير متاح. تحقق من الاتصال وحاول مجددًا.");
        pair("View steps","عرض الخطوات");pair("Route steps","خطوات المسار");
        pair("Start guidance","بدء التوجيه");pair("End guidance","إنهاء التوجيه");
        pair("Destination reached","وصلت إلى الوجهة");pair("You may be off the route","قد تكون خارج المسار");
        pair("Recalculate from your location","أعد الحساب من موقعك");pair("Reroute","إعادة حساب المسار");
        pair("Recenter","توسيط");pair("Now","الآن");
        pair("A more precise location is needed for live guidance.","يلزم موقع أكثر دقة للتوجيه المباشر.");
        pair("Waiting for a precise location","بانتظار تحديد موقع دقيق");
        pair("Route instructions are provided in English.","تعليمات المسار متوفرة باللغة الإنجليزية.");
        pair("Appearance","المظهر");pair("System","النظام");pair("Light","فاتح");pair("Dark","داكن");pair("UI color","لون الواجهة");
        pair("Jade","يشم");pair("Ocean","محيط");pair("Sky","سماوي");pair("Indigo","نيلي");pair("Violet","بنفسجي");
        pair("Plum","برقوقي");pair("Rose","وردي");pair("Coral","مرجاني");pair("Copper","نحاسي");pair("Amber","كهرماني");
        pair("Olive","زيتوني");pair("Forest","غابي");pair("Teal","فيروزي");pair("Slate","أردوازي");pair("Graphite","غرافيتي");pair("Berry","توتي");
        pair("Create your owner profile on this device. Shared publishing requires a hosted Nearli service.",
             "أنشئ ملف صاحب المحل على هذا الجهاز. يتطلب النشر المشترك خدمة نيرلي مستضافة.");
        pair("Enter a valid email address.","أدخل بريدًا إلكترونيًا صالحًا.");
        pair("Shop saved on this device.","تم حفظ المحل على هذا الجهاز.");
        pair("This shop is saved on this device.","هذا المحل محفوظ على هذا الجهاز.");
        pair("Get a reminder every two hours to confirm whether your shop is open or closed.",
             "احصل على تذكير كل ساعتين لتأكيد ما إذا كان محلك مفتوحًا أو مغلقًا.");
        pair("Disable reminders","إيقاف التذكيرات");pair("Reminders disabled.","تم إيقاف التذكيرات.");
        pair("Your location","موقعك الحالي"); pair("Location unavailable","الموقع غير متاح");
        pair("Location permission","إذن الموقع"); pair("Android settings","إعدادات أندرويد");
        pair("Allow location for Nearli in Android settings, or move the map manually.","اسمح لنيرلي بالوصول إلى الموقع من إعدادات أندرويد، أو حرّك الخريطة يدويًا.");
        pair("Check that device location is turned on, or move the map manually.","تحقق من تفعيل الموقع على الجهاز، أو حرّك الخريطة يدويًا.");
        pair("Location settings","إعدادات الموقع"); pair("Find places near you","اعثر على أماكن بالقرب منك");
        pair("Use your location to center the map and find nearby places. Nearby searches send the map area to the place data service. You can also browse the map manually.",
             "استخدم موقعك لتوسيط الخريطة والعثور على الأماكن القريبة. يرسل البحث منطقة الخريطة إلى خدمة بيانات الأماكن. يمكنك أيضًا تصفح الخريطة يدويًا.");
        pair("Browse map","تصفح الخريطة"); pair("Search this area","ابحث في هذه المنطقة");
        pair("Finding places…","جارٍ البحث عن الأماكن…"); pair("Searching…","جارٍ البحث…");
        pair("Unavailable","غير متاح"); pair("No places found · View nearby","لا توجد أماكن · عرض القريب");
        pair("Zoom in on the map to find nearby places.","كبّر الخريطة للعثور على الأماكن القريبة.");
        pair("Search this area to find places.","ابحث في هذه المنطقة للعثور على أماكن.");
        pair("Only places with a recent owner confirmation appear when this filter is on.","عند تفعيل هذا الخيار تظهر فقط الأماكن التي أكد أصحابها حالتها مؤخرًا.");
        pair("Place service is busy. Try again shortly.","خدمة الأماكن مشغولة. حاول مرة أخرى بعد قليل.");
        pair("Could not load places. Check your connection and try again.","تعذر تحميل الأماكن. تحقق من اتصالك وحاول مجددًا.");
        pair("Address not listed","العنوان غير متوفر"); pair("From OpenStreetMap","من OpenStreetMap");
        pair("Opening hours","ساعات العمل"); pair("Hours not listed","ساعات العمل غير متوفرة");
        pair("Open status has not been confirmed by the owner.","لم يؤكد صاحب المكان حالة الفتح.");
        pair("View on OpenStreetMap","عرض على OpenStreetMap");
        pair("Place data service","خدمة بيانات الأماكن"); pair("OpenStreetMap search endpoint","عنوان خدمة البحث في OpenStreetMap");
        pair("Service address","عنوان الخدمة"); pair("Enter a valid HTTPS service address.","أدخل عنوان خدمة صالحًا يبدأ بـ HTTPS.");
        pair("Nearby search uses an OpenStreetMap Overpass service. The public endpoint is for limited use. Set your own hosted endpoint before publishing.",
             "يستخدم البحث القريب خدمة Overpass من OpenStreetMap. الخدمة العامة مخصصة للاستخدام المحدود. حدد خدمة مستضافة خاصة بك قبل النشر.");
        pair("Nearby search privacy","خصوصية البحث القريب"); pair("Manage map area sharing","إدارة مشاركة منطقة الخريطة");
        pair("Enable nearby search","تفعيل البحث القريب"); pair("Allow search","السماح بالبحث"); pair("Disable search","تعطيل البحث");
        pair("To find places, Nearli sends the map center and selected category to this service.","للعثور على الأماكن، يرسل نيرلي مركز الخريطة والفئة المختارة إلى هذه الخدمة.");
        pair("The map uses OpenStreetMap. No API key is needed. Connect to the internet and tap Retry if tiles do not load. Search this area after moving the map to find places. OpenStreetMap places have unconfirmed status until an owner adds and confirms a listing.",
             "تستخدم الخريطة OpenStreetMap دون مفتاح API. اتصل بالإنترنت واضغط إعادة المحاولة إذا لم تظهر الخريطة. بعد تحريك الخريطة ابحث في المنطقة للعثور على أماكن. تبقى حالة أماكن OpenStreetMap غير مؤكدة حتى يؤكدها صاحب المحل.");
        pair("Map","الخريطة"); pair("Nearby","بالقرب منك"); pair("Settings","الإعدادات");
        pair("Nearby places","الأماكن القريبة"); pair("Preferences","التفضيلات"); pair("Location","الموقع");
        pair("Sample listings","أماكن تجريبية");
        pair("These places are fictional examples. Shop owners can add real listings in Settings.","هذه الأماكن أمثلة خيالية. يمكن لأصحاب المحلات إضافة أماكن حقيقية من الإعدادات.");
        pair("Reduce motion","تقليل الحركة"); pair("Sign in or create an account","سجّل الدخول أو أنشئ حسابًا");
        pair("Map and connection","الخريطة والاتصال"); pair("Map help","مساعدة الخريطة");
        pair("About map loading","حول تحميل الخريطة"); pair("Nearli server address","عنوان خادم نيرلي");
        pair("Map data © OpenStreetMap contributors","بيانات الخريطة © مساهمو OpenStreetMap");
        pair("© OpenStreetMap contributors","© مساهمو OpenStreetMap"); pair("Map attribution","مصدر بيانات الخريطة");
        pair("Loading map…","جارٍ تحميل الخريطة…"); pair("Retry","إعادة المحاولة");
        pair("Map could not load. Check your internet connection.","تعذر تحميل الخريطة. تحقق من اتصالك بالإنترنت.");
        pair("The map uses OpenStreetMap. No API key is needed. Connect to the internet and tap Retry if tiles do not load. For a public launch, choose a hosted tile provider or run your own tile server.",
             "تستخدم الخريطة OpenStreetMap ولا تحتاج إلى مفتاح API. اتصل بالإنترنت واضغط إعادة المحاولة إذا لم تظهر الخريطة. عند النشر العام اختر مزود خرائط مستضافًا أو شغّل خادم خرائط خاصًا بك.");
        pair("No browser is available on this device.","لا يوجد متصفح متاح على هذا الجهاز.");
        pair("Neighborhood map. Drag to move or use the zoom buttons.","خريطة الحي. اسحب لتحريكها أو استخدم أزرار التكبير والتصغير.");
        pair("Nearli","نيرلي"); pair("Shop owners","أصحاب المحلات"); pair("Language","اللغة");
        pair("What’s open nearby?","ما الذي يفتح بالقرب منك؟");
        pair("Find your next stop, any time of day.","اعثر على وجهتك التالية في أي وقت.");
        pair("Syria","سوريا"); pair("Damascus, Syria","دمشق، سوريا"); pair("Map area","منطقة الخريطة");
        pair("Search places or streets","ابحث عن مكان أو شارع"); pair("Browse categories","تصفح الفئات");
        pair("Markets","أسواق"); pair("Pharmacies","صيدليات"); pair("Food","مطاعم"); pair("Florists","محلات زهور"); pair("Services","خدمات");
        pair("All places","كل الأماكن");pair("Restaurants","مطاعم");pair("Hospitals","مستشفيات");pair("ATMs","صرافات آلية");pair("Fuel stations","محطات وقود");
        pair("Market","سوق");pair("Pharmacy","صيدلية");pair("Food and drink","مأكولات ومشروبات");pair("Florist","محل زهور");
        pair("Service","خدمة");pair("Hospital or clinic","مستشفى أو عيادة");pair("ATM","صراف آلي");pair("Fuel station","محطة وقود");
        pair("Shopping malls","مراكز تسوق");pair("Shopping mall","مركز تسوق");pair("Shops","محلات");pair("Shop","محل");
        pair("Go to place","انتقل إلى المكان");pair("Search in Google Maps","ابحث في خرائط Google");
        pair("View in Google Maps","اعرض في خرائط Google");pair("Walking directions","اتجاهات المشي");
        pair("Google Maps","خرائط Google");pair("Website","الموقع الإلكتروني");
        pair("No phone app is available on this device.","لا يوجد تطبيق هاتف متاح على هذا الجهاز.");
        pair("Find an area","ابحث عن منطقة");pair("City or neighborhood","مدينة أو حي");pair("Finding area…","جارٍ البحث عن المنطقة…");
        pair("Area search unavailable. Search in Google Maps instead?","البحث عن المنطقة غير متاح. هل تريد البحث في خرائط Google؟");
        pair("Call","اتصل");pair("Website","الموقع الإلكتروني");
        pair("Nearby places","أماكن قريبة");pair("Zoom in on the map to search this area.","كبّر الخريطة للبحث في هذه المنطقة.");
        pair("Places at this location","أماكن في هذا الموقع");pair("Walking","مشيًا");pair("Driving","بالسيارة");
        pair("Walk","مشيًا");pair("Drive","بالسيارة");pair("Clear route","إزالة المسار");
        pair("Route unavailable. Try again or open directions in Maps.","المسار غير متاح. حاول مجددًا أو افتح الاتجاهات في الخرائط.");
        pair("Finding route…","جارٍ إيجاد المسار…");pair("Open directions in Maps","فتح الاتجاهات في الخرائط");
        pair("Showing saved results while updating…","تظهر النتائج المحفوظة أثناء التحديث…");
        pair("Showing saved results. Check your connection to refresh.","تظهر النتائج المحفوظة. تحقق من الاتصال للتحديث.");
        pair("Saved results","نتائج محفوظة");
        pair("Search names or addresses","ابحث بالأسماء أو العناوين");
        pair("Open now only","المفتوح الآن فقط"); pair("Nearby markets","الأسواق القريبة");
        pair("Nearby pharmacies","الصيدليات القريبة"); pair("Nearby food","المطاعم القريبة");
        pair("Nearby florists","محلات الزهور القريبة"); pair("Nearby services","الخدمات القريبة");
        pair("Connected","متصل"); pair("Offline","غير متصل"); pair("Sample","مثال");
        pair("Sample places are marked in their details.","الأماكن التجريبية موضحة في تفاصيلها.");
        pair("No matching places in this area. Move the map or change your filters.","لا توجد أماكن مطابقة في هذه المنطقة. حرّك الخريطة أو غيّر خيارات البحث.");
        pair("Open now","مفتوح الآن"); pair("Closed","مغلق"); pair("Unconfirmed","غير مؤكد");
        pair("Sample place. Hours and status are illustrative.","مكان تجريبي. ساعات العمل والحالة توضيحية.");
        pair("Weekly opening hours","ساعات العمل الأسبوعية"); pair("24 hours","٢٤ ساعة"); pair(" (+1 day)"," (اليوم التالي)");
        pair("Directions","الاتجاهات"); pair("Close","إغلاق"); pair("No maps app is available on this device.","لا يوجد تطبيق خرائط متاح على هذا الجهاز.");
        pair("Zoom in","تكبير"); pair("Zoom out","تصغير"); pair("Use my location","موقعي الحالي");
        pair("Neighborhood map. Drag to move or use the zoom buttons.","خريطة الحي. حرّكها بالسحب أو استخدم أزرار التكبير والتصغير.");
        pair("Tap the map to set the shop location","المس الخريطة لتحديد موقع المحل"); pair("Cancel","إلغاء");
        pair("Finding your location…","جارٍ تحديد موقعك…"); pair("Location permission was declined.","لم يُسمح بالوصول إلى الموقع.");
        pair("Location timed out. Choose a point on the map.","تعذر تحديد الموقع في الوقت المحدد. اختر نقطة على الخريطة.");
        pair("Location is unavailable. You can move the map manually.","الموقع غير متاح. يمكنك تحريك الخريطة يدويًا.");
        pair("Notifications are disabled. You can confirm status in the owner workspace.","الإشعارات معطلة. يمكنك تأكيد الحالة من مساحة أصحاب المحلات.");
        pair("Create your owner account","أنشئ حساب صاحب محل"); pair("Manage your shop and its live status.","أدر محلك وحدّث حالته الحالية.");
        pair("Email address","البريد الإلكتروني"); pair("Password","كلمة المرور"); pair("Create account","إنشاء حساب");
        pair("Shop owner sign in","دخول أصحاب المحلات"); pair("Sign in","تسجيل الدخول"); pair("Create","إنشاء");
        pair("Connection","الاتصال"); pair("Connection settings","إعدادات الاتصال"); pair("Server address","عنوان الخادم");
        pair("Enter the address of the Nearli server. The Android emulator can use 10.0.2.2.","أدخل عنوان خادم نيرلي. يمكن لمحاكي أندرويد استخدام 10.0.2.2.");
        pair("Save","حفظ"); pair("Enter an HTTP or HTTPS server address.","أدخل عنوان خادم يبدأ بـ HTTP أو HTTPS.");
        pair("Server address saved.","تم حفظ عنوان الخادم.");
        pair("Enter a valid email and at least 8 password characters.","أدخل بريدًا إلكترونيًا صحيحًا وكلمة مرور من ٨ أحرف على الأقل.");
        pair("Owner workspace","مساحة صاحب المحل"); pair("Confirm open","تأكيد الفتح"); pair("Confirm closed","تأكيد الإغلاق");
        pair("Confirm your status every 2 hours. After 3 hours it becomes unconfirmed.","أكد حالة المحل كل ساعتين. بعد ٣ ساعات تصبح الحالة غير مؤكدة.");
        pair("Edit shop and hours","تعديل المحل وساعات العمل"); pair("Enable reminders","تفعيل التذكير"); pair("Sign out","تسجيل الخروج");
        pair("Shop status confirmed.","تم تأكيد حالة المحل."); pair("Signed out.","تم تسجيل الخروج.");
        pair("Shop reminders are enabled.","تم تفعيل تذكيرات المحل."); pair("Could not load your shop.","تعذر تحميل محلك.");
        pair("Shop name","اسم المحل"); pair("Address or neighborhood","العنوان أو الحي"); pair("Category","الفئة");
        pair("Latitude","خط العرض"); pair("Longitude","خط الطول"); pair("Choose on map","اختر على الخريطة"); pair("Use location","استخدم موقعي");
        pair("Opens at","يفتح عند" ); pair("Closes at","يغلق عند");
        pair("Equal times mean 24 hours. Closing earlier means the next day.","تساوي الوقتين يعني العمل طوال اليوم. وقت الإغلاق الأسبق يعني اليوم التالي.");
        pair("Current status","الحالة الحالية"); pair("Shop details","تفاصيل المحل"); pair("Save shop","حفظ المحل");
        pair("Check the name, address, coordinates and times.","تحقق من الاسم والعنوان والإحداثيات والأوقات."); pair("Shop saved.","تم حفظ المحل.");
        pair("Cannot reach the Nearli server. Check the connection settings.","تعذر الاتصال بخادم نيرلي. تحقق من إعدادات الاتصال.");
        pair("An account with this email already exists.","يوجد حساب بهذا البريد الإلكتروني بالفعل.");
        pair("Email or password is incorrect.","البريد الإلكتروني أو كلمة المرور غير صحيحة.");
        pair("Enter a valid email and a password of 8–128 characters.","أدخل بريدًا صحيحًا وكلمة مرور من ٨ إلى ١٢٨ حرفًا.");
        pair("Check the shop details and weekly hours.","تحقق من تفاصيل المحل وساعات العمل.");
        pair("Please sign in as a shop owner.","يرجى تسجيل الدخول كصاحب محل.");
        pair("Add your shop first.","أضف محلك أولًا."); pair("Choose open or closed.","اختر مفتوح أو مغلق.");
        pair("Could not save your changes.","تعذر حفظ التغييرات."); pair("Invalid request.","الطلب غير صالح.");
        pair("Not found.","لم يتم العثور عليه.");
        pair("Monday","الاثنين"); pair("Tuesday","الثلاثاء"); pair("Wednesday","الأربعاء"); pair("Thursday","الخميس");
        pair("Friday","الجمعة"); pair("Saturday","السبت"); pair("Sunday","الأحد");
        pair("Mon","اثن"); pair("Tue","ثلا"); pair("Wed","أرب"); pair("Thu","خمي"); pair("Fri","جمع"); pair("Sat","سبت"); pair("Sun","أحد");
        pair("Neighborhood map","خريطة الحي"); pair("Shop status reminders","تذكيرات حالة المحل");
        pair("Confirm your shop status","أكد حالة محلك"); pair("Let nearby customers know if your shop is open or closed.","أخبر الزبائن القريبين إذا كان محلك مفتوحًا أو مغلقًا.");
        pair("Jasmine Market","سوق الياسمين"); pair("Citadel Market","سوق القلعة"); pair("Cedar Grocery","بقالة الأرز");
        pair("Olive Market","سوق الزيتون"); pair("Old City Pharmacy","صيدلية المدينة القديمة"); pair("Rose Pharmacy","صيدلية الورد");
        pair("Damascus Kitchen","مطبخ دمشق"); pair("Morning Bakery","مخبز الصباح"); pair("Jasmine Flowers","زهور الياسمين");
        pair("Garden Flowers","زهور الحديقة"); pair("City Repair","إصلاح المدينة"); pair("Central Laundry","المغسلة المركزية");
        pair("Al Hamidiyah, Damascus","الحميدية، دمشق"); pair("Al Qanawat, Damascus","القنوات، دمشق");
        pair("Bab Touma, Damascus","باب توما، دمشق"); pair("Al Midan, Damascus","الميدان، دمشق");
        pair("Salihiyah, Damascus","الصالحية، دمشق"); pair("Malki, Damascus","المالكي، دمشق");
    }
    static boolean isArabic(Context c){return c.getSharedPreferences("nearli",Context.MODE_PRIVATE).getString("language",Locale.getDefault().getLanguage().equals("ar")?"ar":"en").equals("ar");}
    static String t(String s){return arabic?AR.getOrDefault(s,s):s;}
    static String t(String s,boolean ar){return ar?AR.getOrDefault(s,s):s;}
    static String number(double n,int decimals){
        NumberFormat f=NumberFormat.getNumberInstance(arabic?Locale.forLanguageTag("ar-SY"):Locale.US);
        f.setGroupingUsed(false);f.setMaximumFractionDigits(decimals);f.setMinimumFractionDigits(decimals);return f.format(n);
    }
    static String age(long minutes){
        if(minutes<1)return arabic?"تم التأكيد الآن":"Confirmed just now";
        if(arabic)return minutes<60?"آخر تأكيد قبل "+number(minutes,0)+" دقيقة":"آخر تأكيد قبل "+number(minutes/60,0)+" ساعة";
        return minutes<60?"Confirmed "+minutes+" min ago":"Confirmed "+minutes/60+"h ago";
    }
}
