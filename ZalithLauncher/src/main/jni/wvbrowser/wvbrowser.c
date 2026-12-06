/*
 * Win Visuals in-game browser: JNI side. The game (JVM) calls these natives; they forward to the Android
 * class com.movtery.zalithlauncher.bridge.WebBridge through DALVIK_JAVAVM (same approach as flite_bridge.c).
 * Pixels live in native memory (RGBA). Android writes into it as a direct ByteBuffer, the game reads it as one.
 */
#include <android/log.h>
#include <jni.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define LOG_TAG "WinBrowser"
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

#define MAX_PAGES 8
static const char *BRIDGE_CLASS = "com.movtery.zalithlauncher.bridge.WebBridge";

typedef struct {
    int used;
    int w, h;
    uint8_t *buf;
    size_t cap;
} page_t;

static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static page_t pages[MAX_PAGES];
static JavaVM *dalvik_vm;
static jobject application;
static jclass bridge_class;
static int bridge_ready;
static char diag[300] = "not initialised";
#define DIAG(...) snprintf(diag, sizeof(diag), __VA_ARGS__)
static jmethodID m_create, m_load, m_resize, m_frame, m_touch, m_scroll, m_key, m_back, m_forward, m_reload, m_status, m_destroy;

static JNIEnv *attach_dalvik(void) {
    JNIEnv *env;
    if ((*dalvik_vm)->GetEnv(dalvik_vm, (void **) &env, JNI_VERSION_1_4) == JNI_OK) return env;
    if ((*dalvik_vm)->AttachCurrentThread(dalvik_vm, &env, NULL) != JNI_OK) return NULL;
    return env;
}

static int setup_bridge(JNIEnv *env) {
    jclass app_class = (*env)->GetObjectClass(env, application);
    jmethodID get_loader = app_class == NULL ? NULL
            : (*env)->GetMethodID(env, app_class, "getClassLoader", "()Ljava/lang/ClassLoader;");
    if (app_class != NULL) (*env)->DeleteLocalRef(env, app_class);
    if (get_loader == NULL || (*env)->ExceptionCheck(env)) { DIAG("Application.getClassLoader not found"); goto fail; }
    jobject loader = (*env)->CallObjectMethod(env, application, get_loader);
    jclass loader_class = loader == NULL ? NULL : (*env)->GetObjectClass(env, loader);
    jmethodID load_class = loader_class == NULL ? NULL
            : (*env)->GetMethodID(env, loader_class, "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;");
    if (loader_class != NULL) (*env)->DeleteLocalRef(env, loader_class);
    if (load_class == NULL || (*env)->ExceptionCheck(env)) { DIAG("ClassLoader.loadClass not found"); goto fail; }
    jstring name = (*env)->NewStringUTF(env, BRIDGE_CLASS);
    jclass cls = name == NULL ? NULL : (jclass) (*env)->CallObjectMethod(env, loader, load_class, name);
    if (name != NULL) (*env)->DeleteLocalRef(env, name);
    if (cls == NULL || (*env)->ExceptionCheck(env)) { DIAG("class %s not found by app class loader (removed by R8?)", BRIDGE_CLASS); goto fail; }
    bridge_class = (*env)->NewGlobalRef(env, cls);
    (*env)->DeleteLocalRef(env, cls);
    m_create = (*env)->GetStaticMethodID(env, bridge_class, "create", "(IIILjava/nio/ByteBuffer;[B)Z");
    m_load = (*env)->GetStaticMethodID(env, bridge_class, "load", "(I[B)V");
    m_resize = (*env)->GetStaticMethodID(env, bridge_class, "resize", "(IIILjava/nio/ByteBuffer;)V");
    m_frame = (*env)->GetStaticMethodID(env, bridge_class, "frame", "(I)I");
    m_touch = (*env)->GetStaticMethodID(env, bridge_class, "touch", "(IIFF)V");
    m_scroll = (*env)->GetStaticMethodID(env, bridge_class, "scroll", "(II)V");
    m_key = (*env)->GetStaticMethodID(env, bridge_class, "key", "(IIIZ)V");
    m_back = (*env)->GetStaticMethodID(env, bridge_class, "goBack", "(I)V");
    m_forward = (*env)->GetStaticMethodID(env, bridge_class, "goForward", "(I)V");
    m_reload = (*env)->GetStaticMethodID(env, bridge_class, "reload", "(I)V");
    m_status = (*env)->GetStaticMethodID(env, bridge_class, "status", "(I)[B");
    m_destroy = (*env)->GetStaticMethodID(env, bridge_class, "destroy", "(I)V");
    if ((*env)->ExceptionCheck(env)) { DIAG("method lookup raised an exception"); goto fail; }
    DIAG("a WebBridge method has no matching static signature (create=%d load=%d resize=%d frame=%d touch=%d scroll=%d key=%d back=%d fwd=%d reload=%d status=%d destroy=%d)", m_create!=0, m_load!=0, m_resize!=0, m_frame!=0, m_touch!=0, m_scroll!=0, m_key!=0, m_back!=0, m_forward!=0, m_reload!=0, m_status!=0, m_destroy!=0);
    if (m_create && m_load && m_resize && m_frame && m_touch && m_scroll && m_key && m_back && m_forward && m_reload && m_status && m_destroy) { DIAG("ok"); return 1; }
    return 0;
    return m_create && m_load && m_resize && m_frame && m_touch && m_scroll && m_key && m_back && m_forward
        && m_reload && m_status && m_destroy;
fail:
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    return 0;
}

static int ensure_bridge(void) {
    int ready;
    pthread_mutex_lock(&lock);
    if (!bridge_ready) {
        const char *vm_env = getenv("DALVIK_JAVAVM");
        const char *app_env = getenv("DALVIK_APPLICATION");
        if (vm_env == NULL || app_env == NULL) {
            LOGW("DALVIK_JAVAVM or DALVIK_APPLICATION not set");
            DIAG("env not set: DALVIK_JAVAVM=%s DALVIK_APPLICATION=%s", vm_env ? "set" : "missing", app_env ? "set" : "missing");
        } else {
            dalvik_vm = (JavaVM *) (uintptr_t) strtoull(vm_env, NULL, 10);
            application = (jobject) (uintptr_t) strtoull(app_env, NULL, 16);
            JNIEnv *env = dalvik_vm == NULL || application == NULL ? NULL : attach_dalvik();
            if (env == NULL) { LOGW("Failed to attach Dalvik VM"); DIAG("could not attach to the Android VM (vm=%p app=%p)", (void *) dalvik_vm, (void *) application); }
            else if (setup_bridge(env)) bridge_ready = 1;
            else LOGW("Failed to set up bridge class %s", BRIDGE_CLASS);
        }
    }
    ready = bridge_ready;
    pthread_mutex_unlock(&lock);
    return ready;
}

static void clear_exc(JNIEnv *env) {
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}

static jbyteArray to_bytes(JNIEnv *env, const char *s) {
    jsize n = (jsize) strlen(s);
    jbyteArray a = (*env)->NewByteArray(env, n);
    if (a != NULL) (*env)->SetByteArrayRegion(env, a, 0, n, (const jbyte *) s);
    return a;
}

/* ---- natives for ru.winlaunch.browser.WinBrowserNative (run in the game JVM) ---- */

JNIEXPORT jbyteArray JNICALL Java_ru_winlaunch_browser_WinBrowserNative_diag(JNIEnv *env, jclass cls) {
    (void) cls;
    return to_bytes(env, diag);
}

JNIEXPORT jboolean JNICALL Java_ru_winlaunch_browser_WinBrowserNative_init(JNIEnv *env, jclass cls) {
    return ensure_bridge() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL Java_ru_winlaunch_browser_WinBrowserNative_create(JNIEnv *env, jclass cls, jint w, jint h, jbyteArray url) {
    if (!ensure_bridge() || w <= 0 || h <= 0) return -1;
    int id = -1;
    pthread_mutex_lock(&lock);
    for (int i = 0; i < MAX_PAGES; i++) {
        if (!pages[i].used) { id = i; break; }
    }
    if (id < 0) { pthread_mutex_unlock(&lock); return -1; }
    page_t *p = &pages[id];
    p->cap = (size_t) w * (size_t) h * 4;
    p->buf = calloc(1, p->cap);
    p->w = w; p->h = h;
    p->used = p->buf != NULL;
    pthread_mutex_unlock(&lock);
    if (!p->used) return -1;

    JNIEnv *d = attach_dalvik();
    if (d == NULL) return -1;
    jsize n = (*env)->GetArrayLength(env, url);
    jbyteArray durl = (*d)->NewByteArray(d, n);
    jbyte *tmp = (*env)->GetByteArrayElements(env, url, NULL);
    (*d)->SetByteArrayRegion(d, durl, 0, n, tmp);
    (*env)->ReleaseByteArrayElements(env, url, tmp, JNI_ABORT);
    jobject bb = (*d)->NewDirectByteBuffer(d, p->buf, (jlong) p->cap);
    jboolean ok = (*d)->CallStaticBooleanMethod(d, bridge_class, m_create, id, w, h, bb, durl);
    (*d)->DeleteLocalRef(d, bb);
    (*d)->DeleteLocalRef(d, durl);
    clear_exc(d);
    if (!ok) { free(p->buf); p->buf = NULL; p->used = 0; return -1; }
    return id;
}

JNIEXPORT void JNICALL Java_ru_winlaunch_browser_WinBrowserNative_load(JNIEnv *env, jclass cls, jint id, jbyteArray url) {
    if (!bridge_ready) return;
    JNIEnv *d = attach_dalvik();
    if (d == NULL) return;
    jsize n = (*env)->GetArrayLength(env, url);
    jbyteArray durl = (*d)->NewByteArray(d, n);
    jbyte *tmp = (*env)->GetByteArrayElements(env, url, NULL);
    (*d)->SetByteArrayRegion(d, durl, 0, n, tmp);
    (*env)->ReleaseByteArrayElements(env, url, tmp, JNI_ABORT);
    (*d)->CallStaticVoidMethod(d, bridge_class, m_load, id, durl);
    (*d)->DeleteLocalRef(d, durl);
    clear_exc(d);
}

JNIEXPORT jboolean JNICALL Java_ru_winlaunch_browser_WinBrowserNative_resize(JNIEnv *env, jclass cls, jint id, jint w, jint h) {
    if (!bridge_ready || id < 0 || id >= MAX_PAGES || !pages[id].used || w <= 0 || h <= 0) return JNI_FALSE;
    page_t *p = &pages[id];
    uint8_t *nb = calloc(1, (size_t) w * (size_t) h * 4);
    if (nb == NULL) return JNI_FALSE;
    JNIEnv *d = attach_dalvik();
    if (d == NULL) { free(nb); return JNI_FALSE; }
    size_t ncap = (size_t) w * (size_t) h * 4;
    jobject bb = (*d)->NewDirectByteBuffer(d, nb, (jlong) ncap);
    (*d)->CallStaticVoidMethod(d, bridge_class, m_resize, id, w, h, bb);
    (*d)->DeleteLocalRef(d, bb);
    clear_exc(d);
    /* The old buffer is leaked on purpose for a moment: Android may still be copying into it. */
    uint8_t *old = p->buf;
    p->buf = nb; p->cap = ncap; p->w = w; p->h = h;
    (void) old;
    return JNI_TRUE;
}

/* Direct buffer over the page pixels (RGBA, w*h*4 bytes). Valid until the next resize. */
JNIEXPORT jobject JNICALL Java_ru_winlaunch_browser_WinBrowserNative_pixels(JNIEnv *env, jclass cls, jint id) {
    if (id < 0 || id >= MAX_PAGES || !pages[id].used) return NULL;
    return (*env)->NewDirectByteBuffer(env, pages[id].buf, (jlong) pages[id].cap);
}

JNIEXPORT jint JNICALL Java_ru_winlaunch_browser_WinBrowserNative_frame(JNIEnv *env, jclass cls, jint id) {
    if (!bridge_ready) return -1;
    JNIEnv *d = attach_dalvik();
    if (d == NULL) return -1;
    jint f = (*d)->CallStaticIntMethod(d, bridge_class, m_frame, id);
    clear_exc(d);
    return f;
}

JNIEXPORT void JNICALL Java_ru_winlaunch_browser_WinBrowserNative_touch(JNIEnv *env, jclass cls, jint id, jint action, jfloat x, jfloat y) {
    if (!bridge_ready) return;
    JNIEnv *d = attach_dalvik();
    if (d == NULL) return;
    (*d)->CallStaticVoidMethod(d, bridge_class, m_touch, id, action, x, y);
    clear_exc(d);
}

JNIEXPORT void JNICALL Java_ru_winlaunch_browser_WinBrowserNative_scroll(JNIEnv *env, jclass cls, jint id, jint dy) {
    if (!bridge_ready) return;
    JNIEnv *d = attach_dalvik();
    if (d == NULL) return;
    (*d)->CallStaticVoidMethod(d, bridge_class, m_scroll, id, dy);
    clear_exc(d);
}

JNIEXPORT void JNICALL Java_ru_winlaunch_browser_WinBrowserNative_key(JNIEnv *env, jclass cls, jint id, jint code, jint unicode, jboolean down) {
    if (!bridge_ready) return;
    JNIEnv *d = attach_dalvik();
    if (d == NULL) return;
    (*d)->CallStaticVoidMethod(d, bridge_class, m_key, id, code, unicode, down);
    clear_exc(d);
}

JNIEXPORT void JNICALL Java_ru_winlaunch_browser_WinBrowserNative_nav(JNIEnv *env, jclass cls, jint id, jint what) {
    if (!bridge_ready) return;
    JNIEnv *d = attach_dalvik();
    if (d == NULL) return;
    (*d)->CallStaticVoidMethod(d, bridge_class, what == 0 ? m_back : what == 1 ? m_forward : m_reload, id);
    clear_exc(d);
}

JNIEXPORT jbyteArray JNICALL Java_ru_winlaunch_browser_WinBrowserNative_status(JNIEnv *env, jclass cls, jint id) {
    if (!bridge_ready) return to_bytes(env, "bridge not ready");
    JNIEnv *d = attach_dalvik();
    if (d == NULL) return to_bytes(env, "no dalvik env");
    jbyteArray a = (jbyteArray) (*d)->CallStaticObjectMethod(d, bridge_class, m_status, id);
    clear_exc(d);
    if (a == NULL) return to_bytes(env, "no status");
    jsize n = (*d)->GetArrayLength(d, a);
    jbyte *tmp = (*d)->GetByteArrayElements(d, a, NULL);
    jbyteArray out = (*env)->NewByteArray(env, n);
    (*env)->SetByteArrayRegion(env, out, 0, n, tmp);
    (*d)->ReleaseByteArrayElements(d, a, tmp, JNI_ABORT);
    (*d)->DeleteLocalRef(d, a);
    return out;
}

JNIEXPORT void JNICALL Java_ru_winlaunch_browser_WinBrowserNative_destroy(JNIEnv *env, jclass cls, jint id) {
    if (!bridge_ready || id < 0 || id >= MAX_PAGES || !pages[id].used) return;
    JNIEnv *d = attach_dalvik();
    if (d != NULL) {
        (*d)->CallStaticVoidMethod(d, bridge_class, m_destroy, id);
        clear_exc(d);
    }
    /* Memory is intentionally not freed: Android may still hold the buffer for a last frame. */
    pages[id].used = 0;
}
