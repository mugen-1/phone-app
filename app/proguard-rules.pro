# =============================================================================
# QUY TAC GIU LAI KHI R8 RUT GON BAN RELEASE
# =============================================================================
# R8 doi ten class, method va field de thu nho APK. Cho nao doc ten bang chuoi
# luc chay - Firestore anh xa document theo TEN FIELD, WorkManager dung ten class
# de dung lai worker - deu vo neu bi doi ten. Loi kieu nay chi lo ra o ban
# release, ban debug khong rut gon nen van chay binh thuong.
# =============================================================================


# -----------------------------------------------------------------------------
# STACK TRACE DOC DUOC
# -----------------------------------------------------------------------------
# Giu so dong de mapping file up len Crashlytics dich nguoc ra dung dong code.
# Giau ten file goc, chi de lai so dong.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Chu ky generic, annotation va lop long nhau: Firestore va Gson deu doc qua
# reflection nen mat mot trong ba thu nay la anh xa sai kieu
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses


# -----------------------------------------------------------------------------
# MODEL FIRESTORE
# -----------------------------------------------------------------------------
# Firestore anh xa document <-> POJO bang quy uoc JavaBean: field `orderCode`
# tim getter `getOrderCode()`. R8 doi getter thanh `a()` la ca document doc ve
# rong ma khong nem loi nao.
#
# Cu the trong app nay: toObject(Order.class), toObject(CartItem.class) va
# .set(product) o man Admin them/sua san pham.
-keep class com.example.phoneshopapp.models.** { *; }
-keep class com.example.phoneshopapp.Product { *; }

# Annotation cua Firestore doc luc chay
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.Exclude *;
    @com.google.firebase.firestore.ServerTimestamp *;
    @com.google.firebase.firestore.DocumentId *;
}


# -----------------------------------------------------------------------------
# ENUM
# -----------------------------------------------------------------------------
# valueOf() tra cuu theo ten hang so, va Firestore luu trang thai don duoi dang
# chuoi ("PAID", "SHIPPING") roi doi nguoc lai bang chinh ham nay.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}


# -----------------------------------------------------------------------------
# WORKMANAGER
# -----------------------------------------------------------------------------
# Worker duoc dung lai tu TEN CLASS luu trong database cua WorkManager, khong
# phai tu tham chieu trong code. Doi ten class la cong viec da len lich khong
# bao gio chay lai duoc, ke ca cong viec dat lich tu ban cai truoc.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}


# -----------------------------------------------------------------------------
# GLIDE
# -----------------------------------------------------------------------------
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule {
    <init>(...);
}
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** {
    **[] $VALUES;
    public *;
}
-dontwarn com.bumptech.glide.**


# -----------------------------------------------------------------------------
# GSON
# -----------------------------------------------------------------------------
# TypeToken giu kieu generic bang cach doc chu ky cua lop an ke thua no. Mat chu
# ky la Gson chi con thay List<Object>.
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}


# -----------------------------------------------------------------------------
# ZXING - sinh ma QR VietQR tai may
# -----------------------------------------------------------------------------
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**


# -----------------------------------------------------------------------------
# MPANDROIDCHART - bieu do dashboard Admin
# -----------------------------------------------------------------------------
-keep class com.github.mikephil.charting.** { *; }
-dontwarn com.github.mikephil.charting.**


# -----------------------------------------------------------------------------
# FIREBASE
# -----------------------------------------------------------------------------
# Cac thu vien Firebase deu kem quy tac rieng, day chi la phan chan canh bao ve
# lop khong co tren Android (vi du javax.naming ma gRPC tham chieu toi)
-dontwarn com.google.firebase.**
-dontwarn javax.naming.**
-dontwarn org.slf4j.**


# -----------------------------------------------------------------------------
# GO LOG DEBUG KHOI BAN RELEASE
# -----------------------------------------------------------------------------
# R8 xoa han loi goi Log.d va Log.v, keo theo ca chuoi ghep noi lam tham so -
# ban release khong con in ra du lieu don hang, uid hay noi dung document.
#
# GIU LAI Log.e va Log.w: do la nhung cho that su hong, va chung di cung
# Crashlytics de con lan ra nguyen nhan khi nguoi dung bao loi.
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
}
