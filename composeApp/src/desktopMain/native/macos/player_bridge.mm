#import <AVFoundation/AVFoundation.h>
#import <Cocoa/Cocoa.h>
#import <IOKit/IOKitLib.h>
#import <IOKit/hidsystem/ev_keymap.h>
#import <MediaPlayer/MediaPlayer.h>
#define GL_SILENCE_DEPRECATION
#import <OpenGL/OpenGL.h>
#import <OpenGL/gl3.h>
#import <QuartzCore/QuartzCore.h>
#import <WebKit/WebKit.h>
#import <objc/runtime.h>

#include <jni.h>
#include <mpv/client.h>
#include <mpv/render.h>
#include <mpv/render_gl.h>

#include <atomic>
#include <condition_variable>
#include <array>
#include <clocale>
#include <cmath>
#include <dlfcn.h>
#include <memory>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

#ifndef NX_SUBTYPE_AUX_CONTROL_BUTTONS
#define NX_SUBTYPE_AUX_CONTROL_BUTTONS 8
#endif

#ifndef NX_KEYTYPE_PLAY
#define NX_KEYTYPE_PLAY 16
#endif

#ifndef NX_KEYTYPE_NEXT
#define NX_KEYTYPE_NEXT 17
#endif

#ifndef NX_KEYTYPE_PREVIOUS
#define NX_KEYTYPE_PREVIOUS 18
#endif

#ifndef NX_KEYTYPE_FAST
#define NX_KEYTYPE_FAST 19
#endif

#ifndef NX_KEYTYPE_REWIND
#define NX_KEYTYPE_REWIND 20
#endif

static constexpr double kMaxVolumePercent = 200.0;
static constexpr double kControlsFirstPaintTimeoutSeconds = 12.0;
// A held start plays anyway this long after its first frame if the page never released it.
static constexpr double kStartHoldReleaseTimeoutSeconds = 3.0;
// A held start also waits for the app to finish the start's audio setup (Night mode, preferred
// audio track): it says so by setting this mpv property to "yes". Applied after the release, that
// setup rebuilt the audio chain a moment into playback: 1.6 s of sound was skipped and the picture
// dropped frames to catch up (NUVIO-BUG-50, The Hobbit, 5 Dec 2026).
static const char *const kStartConfiguredProperty = "user-data/nuvio/start-configured";
static constexpr double kStartConfigureTimeoutSeconds = 2.5;

@class PlayerMetalView;
@class MpvWebPlayer;
@class NuvioPlayerOpenGLLayer;

@interface PlayerMetalView : NSView
- (double)edrMax;
- (double)hdrTargetPeakNits;
- (CGSize)drawableSize;
- (void)updateMetalLayerLayout;
- (void)refreshMetalLayerEdrState;
- (void)configureExtendedDynamicRange:(BOOL)enabled primaries:(NSString *)primaries targetPeakNits:(double)targetPeakNits;
- (BOOL)createMpvRenderContext:(mpv_handle *)mpv error:(NSString **)error;
- (void)destroyMpvRenderContext;
- (void)scheduleRenderUpdate;
- (void)setFullscreenTransitionActive:(BOOL)active;
- (int64_t)renderedFrameCount;
@end

@interface NuvioMainThreadPriorityLock : NSObject
- (void)beforeLocking;
- (void)afterLocked;
@end

@interface NuvioPlayerOpenGLLayer : CAOpenGLLayer
@property(nonatomic, assign, getter=isNuvioLiveResize) BOOL nuvioLiveResize;
@property(nonatomic, assign, readonly) GLint bufferDepth;
- (instancetype)initWithOwner:(PlayerMetalView *)owner;
- (void)setMpvRenderContext:(mpv_render_context *)renderContext;
- (void)clearMpvRenderContext;
- (void)requestRender;
- (void)requestRenderForced:(BOOL)force;
- (void)lockAndSetContext;
- (void)unlockContext;
- (int64_t)renderedFrameCount;
@end

@interface PlayerScriptHandler : NSObject <WKScriptMessageHandler>
@property(nonatomic, weak) MpvWebPlayer *player;
@end

@interface PlayerControlsWebView : WKWebView
@end

@implementation PlayerControlsWebView

- (BOOL)isTitleBarPoint:(NSPoint)point {
    NSWindow *window = self.window;
    if (!window
        || !(window.styleMask & NSWindowStyleMaskTitled)
        || !(window.styleMask & NSWindowStyleMaskFullSizeContentView)
        || (window.styleMask & NSWindowStyleMaskFullScreen)) {
        return NO;
    }
    NSRect boundsInWindow = [self convertRect:self.bounds toView:nil];
    return NSPointInRect(point, boundsInWindow)
        && point.y >= NSMaxY(window.contentLayoutRect);
}

- (NSView *)hitTest:(NSPoint)point {
    NSView *view = [super hitTest:point];
    NSPoint pointInWindow = [self.superview convertPoint:point toView:nil];
    return view && [self isTitleBarPoint:pointInWindow] ? self : view;
}

- (void)mouseDown:(NSEvent *)event {
    if ([self isTitleBarPoint:event.locationInWindow]) {
        [self.window performWindowDragWithEvent:event];
        return;
    }
    [super mouseDown:event];
}

@end

@interface MpvWebPlayer : NSObject
- (mpv_handle *)qualityHandle;
- (instancetype)initWithHostView:(NSView *)hostView
                       sourceUrl:(NSString *)sourceUrl
                    headerLines:(NSArray<NSString *> *)headerLines
                   playWhenReady:(BOOL)playWhenReady
                initialPositionMs:(long long)initialPositionMs
                      controlsUrl:(NSString *)controlsUrl
                   decoderPriority:(int)decoderPriority
                           javaVm:(JavaVM *)javaVm
                        eventSink:(jobject)eventSink
                      eventMethod:(jmethodID)eventMethod
                          staging:(BOOL)staging;
- (void)shutdown;
- (void)setStaging:(BOOL)staging;
- (void)revealAfterFirstPaintAnimated:(BOOL)animated;
- (void)releaseStartHold;
- (void)releasePendingStartHoldAfterReveal;
- (void)failIfControlsHaveNotPainted;
- (void)adoptEmbeddedContainer:(NSView *)container;
- (void)updateEmbeddedBounds:(const double *)bounds visible:(BOOL)visible;
- (NSRect)embeddedFrame;
- (uint64_t)videoFrameSignature;
- (void)setNativeControlsVisible:(BOOL)visible;
- (BOOL)controlsOverlayAvailable;
- (void)updateControlsJson:(NSString *)controlsJson;
- (void)evaluateControlsScript:(NSString *)script;
- (void)requestFocus;
- (void)beginWindowDrag;
- (void)reparentSurfaceToHostView:(NSView *)hostView;
- (void)setPaused:(BOOL)paused;
- (BOOL)isPaused;
- (int64_t)renderedFrameCount;
- (void)seekToMilliseconds:(long long)positionMs;
- (void)armAudioStartLeadForSeek;
- (void)seekByMilliseconds:(long long)offsetMs;
- (void)setSpeed:(double)speed;
- (double)speed;
- (void)setVolume:(double)level;
- (double)volume;
- (void)setResizeMode:(int)mode;
- (long long)durationMs;
- (long long)positionMs;
- (long long)bufferedPositionMs;
- (BOOL)isLoading;
- (BOOL)isEnded;
- (NSString *)audioTracksJson;
- (NSString *)subtitleTracksJson;
- (void)selectAudioTrackId:(int)trackId;
- (void)setAudioLanguages:(NSString *)languages;
- (void)selectSubtitleTrackId:(int)trackId;
- (void)addSubtitleUrl:(NSString *)url;
- (void)removeExternalSubtitles;
- (void)removeExternalSubtitlesAndSelect:(int)trackId;
- (void)setSubtitleDelayMs:(int)delayMs;
- (void)setSubtitleVisible:(BOOL)visible;
- (void)applySubtitleStyleWithTextColor:(NSString *)textColor
                        backgroundColor:(NSString *)backgroundColor
                            outlineColor:(NSString *)outlineColor
                             outlineSize:(double)outlineSize
                                    bold:(BOOL)bold
                                fontSize:(double)fontSize
                                  subPos:(int)subPos
                               useLibass:(BOOL)useLibass
                                stripSdh:(BOOL)stripSdh;
- (void)applySubtitleAppearanceWithFont:(NSString *)font
                              fontsDir:(NSString *)fontsDir
                           shadowColor:(NSString *)shadowColor
                          shadowOffset:(double)shadowOffset
                            shadowBlur:(double)shadowBlur;
- (void)handleScriptMessage:(NSDictionary *)message;
- (void)startMpvEventDrain;
- (void)applyVolumeSplit:(double)percent;
- (void)scheduleMpvEventDrain;
- (void)drainMpvEvents;
- (void)stopMpvEventDrain;
- (void)focusControlsWebViewIfNeeded;
- (void)layoutNativeSubviews;
- (void)dispatchMediaKeyPlayerEvent:(NSString *)type;
- (void)activateRemoteCommands;
- (void)deactivateRemoteCommands;
- (void)setNowPlayingArtworkUrlString:(NSString *)urlString;
- (void)setNowPlayingTitle:(NSString *)title subtitle:(NSString *)subtitle artworkUrl:(NSString *)artworkUrl;
- (void)updateNowPlayingWithTitle:(NSString *)title
                         duration:(double)duration
                         position:(double)position
                           paused:(BOOL)paused
                            speed:(double)speed;
- (void)layoutControlsWebViewToBounds:(NSRect)bounds immediate:(BOOL)immediate;
- (void)hostViewBoundsDidChange:(NSNotification *)notification;
- (void)hostViewFrameDidChange:(NSNotification *)notification;
- (void)windowWillEnterFullScreen:(NSNotification *)notification;
- (void)windowDidEnterFullScreen:(NSNotification *)notification;
- (void)windowWillExitFullScreen:(NSNotification *)notification;
- (void)windowDidExitFullScreen:(NSNotification *)notification;
- (void)activateFullscreenTransitionWithReason:(NSString *)reason;
- (void)beginFullscreenTransitionWithReason:(NSString *)reason;
- (void)finishFullscreenTransitionWithReason:(NSString *)reason;
- (void)handleFullscreenTransitionTimer:(NSTimer *)timer;
- (void)schedulePostResizeRefreshWithReason:(NSString *)reason;
- (void)handleResizeSettleTimer:(NSTimer *)timer;
- (void)scheduleControlsResizeEnded;
- (void)handleControlsResizeEndTimer:(NSTimer *)timer;
- (void)beginWindowTrackingWithEdge:(NSInteger)edge;
- (void)trackWindowToMouse:(NSPoint)mouse;
- (void)endWindowTracking;
- (BOOL)isNativeLiveResize;
- (void)configureHdrForCurrentScreenWithReason:(NSString *)reason force:(BOOL)force;
- (void)applyHdrForPolledGamma:(NSString *)gamma primaries:(NSString *)primaries reason:(NSString *)reason force:(BOOL)force;
- (NSEvent *)handleMediaKeyEvent:(NSEvent *)event;
@end

typedef CFDictionaryRef (*CoreDisplayCreateInfoDictionaryFn)(CGDirectDisplayID displayId);

static void setBoolWithSelector(id target, NSString *selectorName, BOOL value) {
    SEL selector = NSSelectorFromString(selectorName);
    if (!target || !selector || ![target respondsToSelector:selector]) {
        return;
    }
    typedef void (*Setter)(id, SEL, BOOL);
    Setter setter = (Setter)[target methodForSelector:selector];
    setter(target, selector, value);
}

static double doubleWithSelector(id target, NSString *selectorName, double fallback) {
    SEL selector = NSSelectorFromString(selectorName);
    if (!target || !selector || ![target respondsToSelector:selector]) {
        return fallback;
    }
    typedef double (*Getter)(id, SEL);
    Getter getter = (Getter)[target methodForSelector:selector];
    return getter(target, selector);
}

// The app's Compose layer (AWTMetalLayer) is tagged sRGB, so Core Animation colour-matches it to
// the display. WebKit renders against the window's colour space, which AWT leaves at the display
// profile, so a web view's pixels reached the screen unconverted: the player page's opening showed
// darker shadows than the same picture in the app's own opening and in the sRGB video layer
// (measured page/app 0.86 at luma 30, the display profile's sRGB curve). An sRGB window makes
// WebKit output sRGB too; the Compose layer keeps its own tag, so the app itself does not change.
static void useSrgbWindowColorSpace(NSWindow *window) {
    NSColorSpace *srgb = NSColorSpace.sRGBColorSpace;
    if (window && ![window.colorSpace isEqual:srgb]) window.colorSpace = srgb;
}

static BOOL setLayerColorSpace(CALayer *layer, CGColorSpaceRef colorSpace) {
    SEL selector = NSSelectorFromString(@"setColorspace:");
    if (!layer || !colorSpace || ![layer respondsToSelector:selector]) {
        return NO;
    }
    typedef void (*Setter)(id, SEL, CGColorSpaceRef);
    Setter setter = (Setter)[layer methodForSelector:selector];
    setter(layer, selector, colorSpace);
    return YES;
}

static BOOL setLayerEdrMetadata(CALayer *layer, double minNits, double maxNits, double opticalOutputScale) {
    if (!layer || maxNits <= 0.0) {
        return NO;
    }

    Class edrMetadataClass = NSClassFromString(@"CAEDRMetadata");
    SEL selector = NSSelectorFromString(@"HDR10MetadataWithMinLuminance:maxLuminance:opticalOutputScale:");
    if (!edrMetadataClass || ![edrMetadataClass respondsToSelector:selector]) {
        return NO;
    }

    typedef id (*Factory)(id, SEL, float, float, float);
    Factory factory = (Factory)[edrMetadataClass methodForSelector:selector];
    id metadata = factory(edrMetadataClass, selector, (float)minNits, (float)maxNits, (float)opticalOutputScale);
    if (!metadata) {
        return NO;
    }

    SEL setterSelector = NSSelectorFromString(@"setEDRMetadata:");
    if (![layer respondsToSelector:setterSelector]) {
        return NO;
    }
    typedef void (*Setter)(id, SEL, id);
    Setter setter = (Setter)[layer methodForSelector:setterSelector];
    setter(layer, setterSelector, metadata);
    return YES;
}

static void clearLayerEdrMetadata(CALayer *layer) {
    SEL selector = NSSelectorFromString(@"setEDRMetadata:");
    if (!layer || ![layer respondsToSelector:selector]) {
        return;
    }
    typedef void (*Setter)(id, SEL, id);
    Setter setter = (Setter)[layer methodForSelector:selector];
    setter(layer, selector, nil);
}

static CGColorSpaceRef copyPqColorSpaceForPrimaries(NSString *primaries) {
    NSString *normalized = [[primaries ?: @"" lowercaseString] stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet];
    CFStringRef name = [normalized isEqualToString:@"display-p3"]
        ? kCGColorSpaceDisplayP3_PQ
        : kCGColorSpaceITUR_2100_PQ;
    return CGColorSpaceCreateWithName(name);
}

static NSString *diagnosticSize(CGSize size) {
    return [NSString stringWithFormat:@"%0.0fx%0.0f", size.width, size.height];
}

static NSString *diagnosticRect(NSRect rect) {
    return [NSString stringWithFormat:
        @"%0.0fx%0.0f@%0.0f,%0.0f",
        rect.size.width,
        rect.size.height,
        rect.origin.x,
        rect.origin.y
    ];
}

static CGDirectDisplayID displayIdForScreen(NSScreen *screen) {
    NSNumber *screenNumber = screen.deviceDescription[@"NSScreenNumber"];
    return screenNumber ? (CGDirectDisplayID)screenNumber.unsignedIntValue : CGMainDisplayID();
}

static double edrMaxForScreen(NSScreen *screen) {
    NSScreen *targetScreen = screen ?: NSScreen.mainScreen;
    double maxValue = doubleWithSelector(
        targetScreen,
        @"maximumPotentialExtendedDynamicRangeColorComponentValue",
        1.0
    );
    if (!std::isfinite(maxValue) || maxValue <= 0.0) {
        return 1.0;
    }
    return maxValue;
}

static CoreDisplayCreateInfoDictionaryFn coreDisplayInfoDictionaryFn(void) {
    static BOOL didLookup = NO;
    static CoreDisplayCreateInfoDictionaryFn fn = nullptr;
    if (!didLookup) {
        didLookup = YES;
        void *handle = dlopen(
            "/System/Library/Frameworks/CoreDisplay.framework/CoreDisplay",
            RTLD_LAZY | RTLD_LOCAL
        );
        fn = (CoreDisplayCreateInfoDictionaryFn)dlsym(
            handle ?: RTLD_DEFAULT,
            "CoreDisplay_DisplayCreateInfoDictionary"
        );
    }
    return fn;
}

static double doubleFromCoreDisplayValue(CFTypeRef value) {
    if (!value) {
        return 0.0;
    }
    CFTypeID typeId = CFGetTypeID(value);
    if (typeId == CFNumberGetTypeID()) {
        double result = 0.0;
        if (CFNumberGetValue((CFNumberRef)value, kCFNumberDoubleType, &result)) {
            return result;
        }
        return 0.0;
    }
    if (typeId == CFDictionaryGetTypeID()) {
        CFDictionaryRef dictionary = (CFDictionaryRef)value;
        double directPeak = doubleFromCoreDisplayValue(
            CFDictionaryGetValue(dictionary, CFSTR("NonReferencePeakHDRLuminance"))
        );
        if (directPeak > 0.0) {
            return directPeak;
        }
        return doubleFromCoreDisplayValue(
            CFDictionaryGetValue(dictionary, CFSTR("DisplayBacklight"))
        );
    }
    return 0.0;
}

static double coreDisplayPeakNitsForScreen(NSScreen *screen) {
    CoreDisplayCreateInfoDictionaryFn fn = coreDisplayInfoDictionaryFn();
    if (!fn) {
        return 0.0;
    }
    CFDictionaryRef info = fn(displayIdForScreen(screen ?: NSScreen.mainScreen));
    if (!info) {
        return 0.0;
    }
    double peak = doubleFromCoreDisplayValue(info);
    CFRelease(info);
    if (!std::isfinite(peak) || peak < 100.0 || peak > 10000.0) {
        return 0.0;
    }
    return peak;
}

static double fixedPointNitsFromRegistryValue(CFTypeRef value) {
    if (!value || CFGetTypeID(value) != CFNumberGetTypeID()) {
        return 0.0;
    }
    double raw = 0.0;
    if (!CFNumberGetValue((CFNumberRef)value, kCFNumberDoubleType, &raw) || raw <= 0.0) {
        return 0.0;
    }
    double nits = raw / 65536.0;
    if (!std::isfinite(nits) || nits < 100.0 || nits > 10000.0) {
        return 0.0;
    }
    return nits;
}

static double ioRegistryPeakNits(void) {
    CFMutableDictionaryRef matching = IOServiceMatching("IOMobileFramebufferShim");
    if (!matching) {
        return 0.0;
    }

    io_iterator_t iterator = IO_OBJECT_NULL;
    kern_return_t result = IOServiceGetMatchingServices(MACH_PORT_NULL, matching, &iterator);
    if (result != KERN_SUCCESS || iterator == IO_OBJECT_NULL) {
        return 0.0;
    }

    double peak = 0.0;
    io_object_t service = IO_OBJECT_NULL;
    while ((service = IOIteratorNext(iterator)) != IO_OBJECT_NULL) {
        CFTypeRef indicatorCap = IORegistryEntryCreateCFProperty(
            service,
            CFSTR("IOMFBIndicatorNitsCap"),
            kCFAllocatorDefault,
            0
        );
        peak = fmax(peak, fixedPointNitsFromRegistryValue(indicatorCap));
        if (indicatorCap) {
            CFRelease(indicatorCap);
        }

        CFTypeRef rtplcCap = IORegistryEntryCreateCFProperty(
            service,
            CFSTR("RTPLCBLNitsCap"),
            kCFAllocatorDefault,
            0
        );
        peak = fmax(peak, fixedPointNitsFromRegistryValue(rtplcCap));
        if (rtplcCap) {
            CFRelease(rtplcCap);
        }

        CFTypeRef backlightCap = IORegistryEntryCreateCFProperty(
            service,
            CFSTR("BLNitsCap"),
            kCFAllocatorDefault,
            0
        );
        peak = fmax(peak, fixedPointNitsFromRegistryValue(backlightCap));
        if (backlightCap) {
            CFRelease(backlightCap);
        }

        IOObjectRelease(service);
    }
    IOObjectRelease(iterator);
    return peak;
}

static double hdrTargetPeakNitsForScreen(NSScreen *screen) {
    double coreDisplayPeak = coreDisplayPeakNitsForScreen(screen);
    if (coreDisplayPeak > 0.0) {
        return coreDisplayPeak;
    }
    double registryPeak = ioRegistryPeakNits();
    if (registryPeak > 0.0) {
        return registryPeak;
    }
    double edrMax = edrMaxForScreen(screen);
    if (edrMax > 1.0) {
        return fmin(fmax(edrMax * 100.0, 100.0), 10000.0);
    }
    return 100.0;
}

static double hdrMetadataMaxNits(void) {
    return 1000.0;
}

static double normalizedHdrMetadataMaxNits(double targetPeakNits) {
    if (std::isfinite(targetPeakNits) && targetPeakNits >= 100.0 && targetPeakNits <= 10000.0) {
        return targetPeakNits;
    }
    return hdrMetadataMaxNits();
}

static CGLPixelFormatObj createPlayerOpenGLPixelFormat(GLint *bufferDepth) {
    CGLPixelFormatObj pixelFormat = nullptr;
    GLint pixelCount = 0;
    CGLPixelFormatAttribute hdrAttributes[] = {
        kCGLPFAOpenGLProfile, (CGLPixelFormatAttribute)kCGLOGLPVersion_3_2_Core,
        kCGLPFAAccelerated,
        kCGLPFADoubleBuffer,
        kCGLPFAColorSize, (CGLPixelFormatAttribute)64,
        kCGLPFAColorFloat,
        kCGLPFANoRecovery,
        kCGLPFAAllowOfflineRenderers,
        (CGLPixelFormatAttribute)0
    };
    CGLError error = CGLChoosePixelFormat(hdrAttributes, &pixelFormat, &pixelCount);
    if (error == kCGLNoError && pixelFormat) {
        if (bufferDepth) {
            *bufferDepth = 16;
        }
        return pixelFormat;
    }

    CGLPixelFormatAttribute fallbackAttributes[] = {
        kCGLPFAOpenGLProfile, (CGLPixelFormatAttribute)kCGLOGLPVersion_3_2_Core,
        kCGLPFAAccelerated,
        kCGLPFADoubleBuffer,
        kCGLPFAColorSize, (CGLPixelFormatAttribute)32,
        kCGLPFANoRecovery,
        kCGLPFAAllowOfflineRenderers,
        (CGLPixelFormatAttribute)0
    };
    pixelFormat = nullptr;
    pixelCount = 0;
    error = CGLChoosePixelFormat(fallbackAttributes, &pixelFormat, &pixelCount);
    if (error == kCGLNoError && pixelFormat) {
        if (bufferDepth) {
            *bufferDepth = 8;
        }
        return pixelFormat;
    }
    return nullptr;
}

static CGLContextObj createPlayerOpenGLContext(CGLPixelFormatObj pixelFormat) {
    CGLContextObj context = nullptr;
    if (!pixelFormat || CGLCreateContext(pixelFormat, nullptr, &context) != kCGLNoError || !context) {
        return nullptr;
    }
    GLint swapInterval = 1;
    CGLSetParameter(context, kCGLCPSwapInterval, &swapInterval);
    CGLEnable(context, kCGLCEMPEngine);
    return context;
}

static void *mpvOpenGLGetProcAddress(void *ctx, const char *name) {
    if (!name) {
        return nullptr;
    }
    CFBundleRef framework = CFBundleGetBundleWithIdentifier(CFSTR("com.apple.opengl"));
    if (!framework) {
        return nullptr;
    }
    CFStringRef symbol = CFStringCreateWithCString(kCFAllocatorDefault, name, kCFStringEncodingASCII);
    if (!symbol) {
        return nullptr;
    }
    void *address = CFBundleGetFunctionPointerForName(framework, symbol);
    CFRelease(symbol);
    return address;
}

@implementation NuvioMainThreadPriorityLock {
    NSCondition *_condition;
    BOOL _mainThreadNeedsLock;
}

- (instancetype)init {
    self = [super init];
    if (!self) {
        return nil;
    }
    _condition = [NSCondition new];
    return self;
}

- (void)beforeLocking {
    [_condition lock];
    if ([NSThread isMainThread]) {
        _mainThreadNeedsLock = YES;
    } else {
        while (_mainThreadNeedsLock) {
            [_condition wait];
        }
    }
    [_condition unlock];
}

- (void)afterLocked {
    if (![NSThread isMainThread]) {
        return;
    }
    [_condition lock];
    _mainThreadNeedsLock = NO;
    [_condition broadcast];
    [_condition unlock];
}

@end

@implementation NuvioPlayerOpenGLLayer {
    __weak PlayerMetalView *_owner;
    CGLPixelFormatObj _pixelFormat;
    CGLContextObj _glContext;
    dispatch_queue_t _renderQueue;
    NSRecursiveLock *_displayLock;
    NuvioMainThreadPriorityLock *_mainThreadPriorityLock;
    NSRecursiveLock *_renderLock;
    mpv_render_context *_renderContext;
    std::atomic_bool _needsFlip;
    std::atomic_bool _forceDraw;
    std::atomic_bool _renderQueued;
    // mpv renders done by drawInCGLContext. A live test reads it to prove a paused, settled
    // player draws nothing (NUVIO-BUG-162).
    std::atomic<int64_t> _renderedFrames;
}

@synthesize nuvioLiveResize = _nuvioLiveResize;
@synthesize bufferDepth = _bufferDepth;

- (instancetype)initWithOwner:(PlayerMetalView *)owner {
    self = [super init];
    if (!self) {
        return nil;
    }
    _owner = owner;
    _renderQueue = dispatch_queue_create("com.nuvio.player.mpvgl", DISPATCH_QUEUE_SERIAL);
    dispatch_set_target_queue(_renderQueue, dispatch_get_global_queue(QOS_CLASS_USER_INTERACTIVE, 0));
    _displayLock = [NSRecursiveLock new];
    _mainThreadPriorityLock = [NuvioMainThreadPriorityLock new];
    _renderLock = [NSRecursiveLock new];
    _needsFlip.store(false);
    _forceDraw.store(false);
    _renderQueued.store(false);
    _pixelFormat = createPlayerOpenGLPixelFormat(&_bufferDepth);
    _glContext = createPlayerOpenGLContext(_pixelFormat);
    self.autoresizingMask = kCALayerWidthSizable | kCALayerHeightSizable;
    self.backgroundColor = NSColor.blackColor.CGColor;
    self.opaque = YES;
    self.asynchronous = NO;
    self.needsDisplayOnBoundsChange = YES;
    if (_bufferDepth > 8) {
        self.contentsFormat = kCAContentsFormatRGBA16Float;
    }
    return self;
}

- (void)dealloc {
    if (_glContext) {
        CGLReleaseContext(_glContext);
        _glContext = nullptr;
    }
    if (_pixelFormat) {
        CGLReleasePixelFormat(_pixelFormat);
        _pixelFormat = nullptr;
    }
}

- (void)setNuvioLiveResize:(BOOL)nuvioLiveResize {
    if (_nuvioLiveResize == nuvioLiveResize) {
        return;
    }
    _nuvioLiveResize = nuvioLiveResize;
    if (nuvioLiveResize) {
        self.asynchronous = YES;
        [self requestRenderForced:YES];
    } else {
        self.asynchronous = NO;
    }
}

- (CGLPixelFormatObj)copyCGLPixelFormatForDisplayMask:(uint32_t)mask {
    return _pixelFormat ? CGLRetainPixelFormat(_pixelFormat) : nullptr;
}

- (CGLContextObj)copyCGLContextForPixelFormat:(CGLPixelFormatObj)pixelFormat {
    return _glContext ? CGLRetainContext(_glContext) : nullptr;
}

- (BOOL)canDrawInCGLContext:(CGLContextObj)ctx
                pixelFormat:(CGLPixelFormatObj)pf
               forLayerTime:(CFTimeInterval)t
                displayTime:(const CVTimeStamp *)ts {
    if (_nuvioLiveResize && [NSThread isMainThread]) {
        return NO;
    }
    if (!_nuvioLiveResize) {
        self.asynchronous = NO;
    }

    return _forceDraw.load() || _needsFlip.load();
}

- (void)drawInCGLContext:(CGLContextObj)ctx
             pixelFormat:(CGLPixelFormatObj)pf
            forLayerTime:(CFTimeInterval)t
             displayTime:(const CVTimeStamp *)ts {
    [_renderLock lock];
    mpv_render_context *renderContext = _renderContext;
    _needsFlip.store(false);
    _forceDraw.store(false);
    if (!renderContext) {
        glClearColor(0.0, 0.0, 0.0, 1.0);
        glClear(GL_COLOR_BUFFER_BIT);
        glFlush();
        [_renderLock unlock];
        return;
    }

    GLint framebuffer = 0;
    glGetIntegerv(GL_DRAW_FRAMEBUFFER_BINDING, &framebuffer);
    CGFloat scale = self.contentsScale > 0.0 ? self.contentsScale : 1.0;
    CGSize drawableSize = CGSizeMake(
        llround(self.bounds.size.width * scale),
        llround(self.bounds.size.height * scale)
    );
    if (drawableSize.width <= 1.0 || drawableSize.height <= 1.0) {
        glClearColor(0.0, 0.0, 0.0, 1.0);
        glClear(GL_COLOR_BUFFER_BIT);
        glFlush();
        [_renderLock unlock];
        return;
    }
    glViewport(0, 0, (GLsizei)drawableSize.width, (GLsizei)drawableSize.height);
    mpv_opengl_fbo fbo = {
        (int)framebuffer,
        (int)drawableSize.width,
        (int)drawableSize.height,
        0
    };
    int flipY = 1;
    int depth = (int)_bufferDepth;
    mpv_render_param params[] = {
        { MPV_RENDER_PARAM_OPENGL_FBO, &fbo },
        { MPV_RENDER_PARAM_FLIP_Y, &flipY },
        { MPV_RENDER_PARAM_DEPTH, &depth },
        { MPV_RENDER_PARAM_INVALID, nullptr }
    };
    mpv_render_context_render(renderContext, params);
    mpv_render_context_report_swap(renderContext);
    glFlush();
    _renderedFrames.fetch_add(1);
    [_renderLock unlock];
}

- (int64_t)renderedFrameCount {
    return _renderedFrames.load();
}

- (void)display {
    [_mainThreadPriorityLock beforeLocking];
    [_displayLock lock];
    [_mainThreadPriorityLock afterLocked];
    if ([NSThread isMainThread]) {
        [super display];
    } else {
        [CATransaction begin];
        [super display];
        [CATransaction commit];
    }
    [CATransaction flush];
    [_displayLock unlock];
}

- (void)setMpvRenderContext:(mpv_render_context *)renderContext {
    [_renderLock lock];
    _renderContext = renderContext;
    _forceDraw.store(true);
    [_renderLock unlock];
    [self requestRenderForced:YES];
}

- (void)clearMpvRenderContext {
    [_renderLock lock];
    _renderContext = nullptr;
    _needsFlip.store(false);
    _forceDraw.store(true);
    [_renderLock unlock];
}

- (void)requestRender {
    [self requestRenderForced:NO];
}

- (void)requestRenderForced:(BOOL)force {
    if (force) {
        _forceDraw.store(true);
    }
    _needsFlip.store(true);
    bool expected = false;
    if (!_renderQueued.compare_exchange_strong(expected, true)) {
        return;
    }

    dispatch_async(_renderQueue, ^{
        self->_renderQueued.store(false);
        [self display];
    });
}

- (void)lockAndSetContext {
    if (!_glContext) {
        return;
    }
    CGLLockContext(_glContext);
    CGLSetCurrentContext(_glContext);
}

- (void)unlockContext {
    if (!_glContext) {
        return;
    }
    CGLUnlockContext(_glContext);
}

@end

static void mpvRenderUpdateCallback(void *callbackContext) {
    PlayerMetalView *view = (__bridge PlayerMetalView *)callbackContext;
    [view scheduleRenderUpdate];
}

@implementation PlayerMetalView {
    NuvioPlayerOpenGLLayer *_openGLLayer;
    mpv_render_context *_mpvRenderContext;
    BOOL _hasConfiguredEdr;
    BOOL _edrEnabled;
    BOOL _fullscreenTransitionActive;
    // What updateMetalLayerLayout last applied. The controls tick lays out twice a second, and a
    // paused player gets no mpv frame callbacks, so a render request on every layout redrew the
    // same paused frame for nothing (NUVIO-BUG-162). Only a real change asks for a render now.
    BOOL _hasAppliedLayerLayout;
    NSRect _appliedLayerBounds;
    CGFloat _appliedLayerScale;
    BOOL _appliedLayerLiveResize;
    __weak NSWindow *_appliedLayerWindow;
    __weak NSScreen *_appliedLayerScreen;
    NSString *_edrPrimaries;
    NSString *_lastAppliedEdrLayerKey;
    double _edrMetadataMaxNits;
}

- (instancetype)initWithFrame:(NSRect)frameRect {
    self = [super initWithFrame:frameRect];
    if (!self) {
        return nil;
    }

    self.autoresizingMask = NSViewWidthSizable | NSViewHeightSizable;
    self.wantsLayer = YES;
    _openGLLayer = [[NuvioPlayerOpenGLLayer alloc] initWithOwner:self];
    _openGLLayer.frame = self.bounds;
    _openGLLayer.contentsGravity = kCAGravityResize;
    self.layer = _openGLLayer;
    [self updateMetalLayerLayout];
    return self;
}

- (BOOL)isOpaque {
    return YES;
}

- (CALayer *)makeBackingLayer {
    return _openGLLayer ?: [[NuvioPlayerOpenGLLayer alloc] initWithOwner:self];
}

- (void)layout {
    [super layout];
    [self updateMetalLayerLayout];
}

- (void)setFrameSize:(NSSize)newSize {
    [super setFrameSize:newSize];
    [self updateMetalLayerLayout];
}

- (void)setBoundsSize:(NSSize)newSize {
    [super setBoundsSize:newSize];
    [self updateMetalLayerLayout];
}

- (void)viewDidMoveToWindow {
    [super viewDidMoveToWindow];
    [self updateMetalLayerLayout];
    setBoolWithSelector(self, @"setWantsExtendedDynamicRangeContent:", YES);
    setBoolWithSelector(self.window, @"setWantsExtendedDynamicRangeContent:", YES);
    setBoolWithSelector(self.window.contentView, @"setWantsExtendedDynamicRangeContent:", YES);
    setBoolWithSelector(_openGLLayer, @"setWantsExtendedDynamicRangeContent:", YES);
}

- (void)viewWillStartLiveResize {
    [super viewWillStartLiveResize];
    _openGLLayer.nuvioLiveResize = YES;
}

- (void)viewDidEndLiveResize {
    [super viewDidEndLiveResize];
    // The bridge clears resize mode on its settle timer, after AppKit has
    // finished the release/fullscreen layout burst.
}

- (void)setFullscreenTransitionActive:(BOOL)active {
    _fullscreenTransitionActive = active;
    BOOL transitionLike = active || self.inLiveResize || self.window.inLiveResize;
    _openGLLayer.nuvioLiveResize = transitionLike;
    if (!transitionLike) {
        [self updateMetalLayerLayout];
        [_openGLLayer requestRenderForced:YES];
    }
}

- (void)updateMetalLayerLayout {
    if (!_openGLLayer) {
        return;
    }

    NSSize boundsSize = self.bounds.size;
    if (boundsSize.width <= 1.0 || boundsSize.height <= 1.0) {
        return;
    }

    CGFloat scale = self.window.backingScaleFactor > 0.0
        ? self.window.backingScaleFactor
        : NSScreen.mainScreen.backingScaleFactor;
    BOOL liveResize = self.inLiveResize || self.window.inLiveResize || _fullscreenTransitionActive;
    NSRect bounds = self.bounds;
    BOOL layoutChanged = !_hasAppliedLayerLayout
        || !NSEqualRects(bounds, _appliedLayerBounds)
        || scale != _appliedLayerScale
        || liveResize != _appliedLayerLiveResize
        || self.window != _appliedLayerWindow
        || self.window.screen != _appliedLayerScreen;
    _hasAppliedLayerLayout = YES;
    _appliedLayerBounds = bounds;
    _appliedLayerScale = scale;
    _appliedLayerLiveResize = liveResize;
    _appliedLayerWindow = self.window;
    _appliedLayerScreen = self.window.screen;
    [CATransaction begin];
    [CATransaction setDisableActions:YES];
    _openGLLayer.nuvioLiveResize = liveResize;
    _openGLLayer.contentsScale = scale;
    _openGLLayer.frame = bounds;
    if (!liveResize) {
        // Requests its own render when the HDR/SDR state changes.
        [self refreshMetalLayerEdrState];
        if (layoutChanged) {
            [_openGLLayer requestRenderForced:NO];
        }
    }
    [CATransaction commit];
}

- (int64_t)renderedFrameCount {
    return _openGLLayer ? [_openGLLayer renderedFrameCount] : 0;
}

- (void)refreshMetalLayerEdrState {
    if (!_hasConfiguredEdr || !_openGLLayer) {
        return;
    }
    NSString *stateKey = [NSString stringWithFormat:
        @"%@:%@:%0.0f",
        _edrEnabled ? @"hdr" : @"sdr",
        _edrPrimaries ?: @"auto",
        normalizedHdrMetadataMaxNits(_edrMetadataMaxNits)
    ];
    if (_lastAppliedEdrLayerKey && [_lastAppliedEdrLayerKey isEqualToString:stateKey]) {
        return;
    }

    setBoolWithSelector(self, @"setWantsExtendedDynamicRangeContent:", YES);
    setBoolWithSelector(self.window, @"setWantsExtendedDynamicRangeContent:", YES);
    setBoolWithSelector(self.window.contentView, @"setWantsExtendedDynamicRangeContent:", YES);
    setBoolWithSelector(_openGLLayer, @"setWantsExtendedDynamicRangeContent:", YES);

    CGColorSpaceRef colorSpace = _edrEnabled
        ? copyPqColorSpaceForPrimaries(_edrPrimaries)
        : CGColorSpaceCreateWithName(kCGColorSpaceSRGB);
    if (colorSpace) {
        setLayerColorSpace(_openGLLayer, colorSpace);
        CGColorSpaceRelease(colorSpace);
    }

    if (_edrEnabled) {
        setLayerEdrMetadata(_openGLLayer, 0.0, normalizedHdrMetadataMaxNits(_edrMetadataMaxNits), 1.0);
    } else {
        clearLayerEdrMetadata(_openGLLayer);
    }
    _lastAppliedEdrLayerKey = [stateKey copy];
    [_openGLLayer requestRender];
}

- (void)configureExtendedDynamicRange:(BOOL)enabled primaries:(NSString *)primaries targetPeakNits:(double)targetPeakNits {
    _hasConfiguredEdr = YES;
    _edrEnabled = enabled;
    _edrPrimaries = [primaries copy];
    _edrMetadataMaxNits = enabled ? normalizedHdrMetadataMaxNits(targetPeakNits) : hdrMetadataMaxNits();
    _lastAppliedEdrLayerKey = nil;

    setBoolWithSelector(self, @"setWantsExtendedDynamicRangeContent:", YES);
    setBoolWithSelector(self.window, @"setWantsExtendedDynamicRangeContent:", YES);
    setBoolWithSelector(self.window.contentView, @"setWantsExtendedDynamicRangeContent:", YES);
    setBoolWithSelector(_openGLLayer, @"setWantsExtendedDynamicRangeContent:", YES);

    CGColorSpaceRef colorSpace = enabled
        ? copyPqColorSpaceForPrimaries(primaries)
        : CGColorSpaceCreateWithName(kCGColorSpaceSRGB);
    if (colorSpace) {
        setLayerColorSpace(_openGLLayer, colorSpace);
    }
    if (colorSpace) {
        CGColorSpaceRelease(colorSpace);
    }

    if (enabled) {
        setLayerEdrMetadata(_openGLLayer, 0.0, _edrMetadataMaxNits, 1.0);
    } else {
        clearLayerEdrMetadata(_openGLLayer);
    }
    _lastAppliedEdrLayerKey = [[NSString stringWithFormat:
        @"%@:%@:%0.0f",
        enabled ? @"hdr" : @"sdr",
        primaries ?: @"auto",
        _edrMetadataMaxNits
    ] copy];
    [_openGLLayer requestRender];
}

- (BOOL)createMpvRenderContext:(mpv_handle *)mpv error:(NSString **)error {
    if (_mpvRenderContext) {
        return YES;
    }
    if (!_openGLLayer) {
        if (error) {
            *error = @"OpenGL layer unavailable";
        }
        return NO;
    }

    [_openGLLayer lockAndSetContext];
    const char *apiType = MPV_RENDER_API_TYPE_OPENGL;
    mpv_opengl_init_params initParams = {
        mpvOpenGLGetProcAddress,
        nullptr
    };
    mpv_render_param params[] = {
        { MPV_RENDER_PARAM_API_TYPE, (void *)apiType },
        { MPV_RENDER_PARAM_OPENGL_INIT_PARAMS, &initParams },
        { MPV_RENDER_PARAM_INVALID, nullptr }
    };
    int result = mpv_render_context_create(&_mpvRenderContext, mpv, params);
    [_openGLLayer unlockContext];
    if (result < 0) {
        if (error) {
            *error = [NSString stringWithFormat:@"mpv_render_context_create failed: %s", mpv_error_string(result)];
        }
        return NO;
    }

    [_openGLLayer setMpvRenderContext:_mpvRenderContext];
    mpv_render_context_set_update_callback(
        _mpvRenderContext,
        mpvRenderUpdateCallback,
        (__bridge void *)self
    );
    return YES;
}

- (void)destroyMpvRenderContext {
    if (!_mpvRenderContext) {
        return;
    }
    mpv_render_context *renderContext = _mpvRenderContext;
    _mpvRenderContext = nullptr;
    mpv_render_context_set_update_callback(renderContext, nullptr, nullptr);
    [_openGLLayer clearMpvRenderContext];
    [_openGLLayer lockAndSetContext];
    mpv_render_context_free(renderContext);
    [_openGLLayer unlockContext];
}

- (void)scheduleRenderUpdate {
    [_openGLLayer requestRender];
}

- (double)edrMax {
    return edrMaxForScreen(self.window.screen ?: NSScreen.mainScreen);
}

- (double)hdrTargetPeakNits {
    return hdrTargetPeakNitsForScreen(self.window.screen ?: NSScreen.mainScreen);
}

- (CGSize)drawableSize {
    if (!_openGLLayer) {
        return CGSizeZero;
    }
    CGFloat scale = _openGLLayer.contentsScale > 0.0 ? _openGLLayer.contentsScale : 1.0;
    return CGSizeMake(
        llround(_openGLLayer.bounds.size.width * scale),
        llround(_openGLLayer.bounds.size.height * scale)
    );
}

@end

@implementation PlayerScriptHandler
- (void)userContentController:(WKUserContentController *)userContentController
      didReceiveScriptMessage:(WKScriptMessage *)message {
    if ([message.body isKindOfClass:[NSDictionary class]]) {
        [self.player handleScriptMessage:(NSDictionary *)message.body];
    }
}
@end

static NSString *javaScriptStringLiteral(NSString *value) {
    NSArray *array = @[value ?: @""];
    NSError *error = nil;
    NSData *data = [NSJSONSerialization dataWithJSONObject:array options:0 error:&error];
    if (!data) {
        return @"\"\"";
    }
    NSString *jsonArray = [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding];
    if (jsonArray.length < 2) {
        return @"\"\"";
    }
    return [jsonArray substringWithRange:NSMakeRange(1, jsonArray.length - 2)];
}

// --- A held start with mpv's avfoundation audio output (NUVIO-BUG-50) ---
//
// That output starts its clock (AVSampleBufferRenderSynchronizer setRate:1) and stamps its first
// samples "now". The renderer needs about 0.2 s before anything is audible and drops the samples
// whose time has passed, so the first quarter second of sound was cut off (measured with a stepped
// tone and the microphone, see HeldStartLiveTest). mpv has no option for it. So for the start of a
// held playback:
//  - the clock stays stopped for kAudioStartQueueSeconds while the first samples queue up. With
//    samples already queued the renderer drops nothing: it starts the clock's time late instead,
//    by about kAudioStartOutputSeconds (measured 175 ms on the built-in speakers).
//  - the clock itself only shows that late start about half a second after it happened, and mpv
//    then froze the picture for it. So until the clock has caught up with it (or
//    kAudioStartSettleSeconds have passed) currentTime reports the time the sound is really at:
//    mpv knows how late the sound is and keeps the picture on its first frame until then.
static constexpr double kAudioStartQueueSeconds = 0.06;
static constexpr double kAudioStartOutputSeconds = 0.15;
static constexpr double kAudioStartSettleSeconds = 1.5;
static constexpr double kAudioStartLeadSeconds = kAudioStartQueueSeconds + kAudioStartOutputSeconds;
static std::atomic_bool gAudioStartLeadArmed{false};

@interface NuvioAudioStartLead : NSObject {
@public
    double startAt;  // CACurrentMediaTime() at which the clock really starts, 0 once the start has settled.
    double base;     // The stopped clock's time, the first sample's timestamp.
    BOOL firstRead;  // The first read stamps the first sample: it gets the real (stopped) time.
    int generation;
}
@end
@implementation NuvioAudioStartLead
@end

static NuvioAudioStartLead *audioStartLeadFor(id synchronizer, BOOL create) {
    static char key;
    NuvioAudioStartLead *lead = objc_getAssociatedObject(synchronizer, &key);
    if (!lead && create) {
        lead = [NuvioAudioStartLead new];
        objc_setAssociatedObject(synchronizer, &key, lead, OBJC_ASSOCIATION_RETAIN);
    }
    return lead;
}

static void installAudioStartLead() {
    static dispatch_once_t once;
    dispatch_once(&once, ^{
        Class cls = [AVSampleBufferRenderSynchronizer class];
        SEL rateSel = @selector(setRate:);
        SEL timeSel = @selector(currentTime);
        Method rateMethod = class_getInstanceMethod(cls, rateSel);
        Method timeMethod = class_getInstanceMethod(cls, timeSel);
        if (!rateMethod || !timeMethod) return;
        void (*setRate)(id, SEL, float) = (void (*)(id, SEL, float))method_getImplementation(rateMethod);
        CMTime (*currentTime)(id, SEL) = (CMTime (*)(id, SEL))method_getImplementation(timeMethod);
        method_setImplementation(rateMethod, imp_implementationWithBlock(^(AVSampleBufferRenderSynchronizer *me, float rate) {
            BOOL armed = rate > 0 && gAudioStartLeadArmed.exchange(false);
            NuvioAudioStartLead *lead = audioStartLeadFor(me, armed);
            if (!lead) {
                setRate(me, rateSel, rate);
                return;
            }
            @synchronized (lead) {
                int mine = ++lead->generation;
                if (!armed || me.rate > 0) {
                    lead->startAt = 0;
                    setRate(me, rateSel, rate);
                    return;
                }
                lead->base = CMTimeGetSeconds(currentTime(me, timeSel));
                lead->firstRead = YES;
                lead->startAt = CACurrentMediaTime() + kAudioStartQueueSeconds;
                dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(kAudioStartQueueSeconds * NSEC_PER_SEC)),
                               dispatch_get_global_queue(QOS_CLASS_USER_INTERACTIVE, 0), ^{
                    @synchronized (lead) {
                        if (lead->generation != mine) return;
                        setRate(me, rateSel, rate);
                    }
                });
            }
        }));
        method_setImplementation(timeMethod, imp_implementationWithBlock(^CMTime(AVSampleBufferRenderSynchronizer *me) {
            NuvioAudioStartLead *lead = audioStartLeadFor(me, NO);
            if (lead) {
                @synchronized (lead) {
                    if (lead->firstRead) {
                        lead->firstRead = NO;
                    } else if (lead->startAt > 0) {
                        double now = CACurrentMediaTime();
                        // Where the sound really is: the first sample is heard at startAt + the output's start-up.
                        double heard = lead->base + (now - lead->startAt - kAudioStartOutputSeconds);
                        double clock = CMTimeGetSeconds(currentTime(me, timeSel));
                        if (now >= lead->startAt && (clock <= heard + 0.005 || now - lead->startAt > kAudioStartSettleSeconds)) {
                            lead->startAt = 0;
                        } else {
                            return CMTimeMakeWithSeconds(heard, 1000000000);
                        }
                    }
                }
            }
            return currentTime(me, timeSel);
        }));
    });
}

static void setMpvOptionString(mpv_handle *mpv, const char *name, const char *value) {
    mpv_set_option_string(mpv, name, value);
}

@implementation MpvWebPlayer {
    NSView *_hostView;
    NSView *_embeddedContainer;
    BOOL _nativeControlsVisible;
    BOOL _isStaging;
    BOOL _awaitingFirstPaint;
    PlayerMetalView *_videoView;
    WKWebView *_webView;
    PlayerScriptHandler *_scriptHandler;
    mpv_handle *_mpv;
    NSTimer *_timer;
    NSTimer *_resizeSettleTimer;
    NSTimer *_fullscreenTransitionTimer;
    NSTimer *_controlsResizeEndTimer;
    id _mediaKeyMonitor;
    id _windowTrackingMonitor;
    __weak NSWindow *_windowTrackingWindow;
    NSInteger _windowTrackingEdge;
    NSPoint _windowTrackingStartMouse;
    NSRect _windowTrackingStartFrame;
    BOOL _remoteCommandsActive;
    NSString *_lastNowPlayingTitle;
    BOOL _lastNowPlayingPaused;
    double _lastNowPlayingDuration;
    double _lastNowPlayingPosition;
    double _lastNowPlayingSpeed;
    NSTimeInterval _lastNowPlayingPushedAt;
    NSString *_nowPlayingArtworkUrl;
    MPMediaItemArtwork *_nowPlayingArtwork;
    NSURLSessionDataTask *_nowPlayingArtworkTask;
    NSString *_nowPlayingTitleOverride;
    NSString *_nowPlayingSubtitle;
    BOOL _nowPlayingMetadataDirty;
    JavaVM *_javaVm;
    jobject _eventSink;
    jmethodID _eventMethod;
    NSString *_lastConfiguredHdrKey;
    NSString *_lastResizeRefreshKey;
    dispatch_queue_t _mpvEventQueue;
    // Drains mpv's event queue (property observations, async replies, log lines).
    dispatch_queue_t _mpvDrainQueue;
    std::atomic_bool _mpvDrainStopped;
    // True once mpv reports current-ao == avfoundation. That AO buffers deeply
    // inside AVSampleBufferAudioRenderer, so softvol changes lag; its own
    // renderer volume (ao-volume) applies instantly.
    std::atomic_bool _aoIsAvfoundation;
    std::atomic<double> _requestedVolumePercent;
    BOOL _didFocusControlsWebView;
    BOOL _controlsWebReady;
    BOOL _didLogControlsError;
    BOOL _fullscreenTransitionActive;
    NSString *_pendingControlsJson;
    double _initialStartSeconds;
    BOOL _controlsSyncInFlight;
    NSRect _lastAppliedNativeLayoutBounds;
    BOOL _lastAppliedNativeLayoutWasLiveResize;
    NSTimeInterval _lightweightResizeSettleUntil;
    NSSize _lastControlsViewportNudgeSize;
    NSTimeInterval _lastControlsViewportNudgeAt;
    std::atomic<double> _cachedDurationSeconds;
    std::atomic<double> _cachedPositionSeconds;
    std::mutex _cachedPositionLock;
    double _cachedPositionStamp;
    uint64_t _cachedPositionGeneration;
    std::atomic<double> _cachedCacheAheadSeconds;
    std::atomic<double> _cachedSpeed;
    std::atomic_bool _cachedPaused;
    std::atomic_bool _cachedLoading;
    std::atomic_bool _cachedEnded;
    // Held start: a fresh load that should play stays paused on its first frame until the controls
    // page lets its opening go ("startPlayback"), so no sound plays under the opaque opening.
    // Reported as playing (loading until the first frame is up) so the app sees a normal start.
    std::atomic_bool _startHeld;
    std::atomic_bool _startFrameReady;
    std::atomic_bool _startConfigured;
    std::atomic<double> _startFrameReadyAt;
    BOOL _startReleaseAfterReveal;
    BOOL _startReleaseAfterFrame;
    BOOL _hasAppliedSubtitleStyle;
    BOOL _appliedSubtitleUseLibass;
    NSString *_appliedSubtitleTextColor;
    NSString *_appliedSubtitleBackgroundColor;
    NSString *_appliedSubtitleOutlineColor;
    double _appliedSubtitleOutlineSize;
    BOOL _appliedSubtitleBold;
    double _appliedSubtitleFontSize;
    int64_t _appliedSubtitlePosition;
    BOOL _appliedSubtitleStripSdh;
}

- (instancetype)initWithHostView:(NSView *)hostView
                       sourceUrl:(NSString *)sourceUrl
                    headerLines:(NSArray<NSString *> *)headerLines
                   playWhenReady:(BOOL)playWhenReady
                initialPositionMs:(long long)initialPositionMs
                      controlsUrl:(NSString *)controlsUrl
                   decoderPriority:(int)decoderPriority
                           javaVm:(JavaVM *)javaVm
                        eventSink:(jobject)eventSink
                      eventMethod:(jmethodID)eventMethod
                          staging:(BOOL)staging {
    self = [super init];
    if (!self) {
        return nil;
    }

    _isStaging = staging;
    _cachedDurationSeconds.store(0.0);
    _cachedPositionSeconds.store(initialPositionMs > 0 ? (double)initialPositionMs / 1000.0 : 0.0);
    _cachedPositionStamp = CACurrentMediaTime();
    _cachedCacheAheadSeconds.store(0.0);
    _cachedSpeed.store(1.0);
    _cachedPaused.store(!playWhenReady);
    _cachedLoading.store(true);
    _cachedEnded.store(false);
    _startHeld.store(false);
    _startFrameReady.store(false);
    _startConfigured.store(false);
    _startFrameReadyAt.store(0.0);
    _startReleaseAfterReveal = NO;
    _startReleaseAfterFrame = NO;
    _mpvEventQueue = dispatch_queue_create("com.nuvio.desktop.mpv-events", DISPATCH_QUEUE_SERIAL);
    _mpvDrainQueue = dispatch_queue_create("com.nuvio.desktop.mpv-drain", DISPATCH_QUEUE_SERIAL);
    _mpvDrainStopped.store(false);
    _aoIsAvfoundation.store(false);
    _requestedVolumePercent.store(100.0);
    _javaVm = javaVm;
    _eventSink = eventSink;
    _eventMethod = eventMethod;

    _hostView = hostView;
    _nativeControlsVisible = YES;
    _hostView.wantsLayer = YES;
    _hostView.layer.backgroundColor = NSColor.blackColor.CGColor;
    // Smooth start: stay invisible over the app's own opening screen until the controls page has
    // painted its opening (it sends "firstPaint"), then fade in. Without this the empty black host
    // and the half-loaded page showed for seconds between the two openings.
    if (!staging) {
        _awaitingFirstPaint = YES;
        __weak MpvWebPlayer *weakSelf = self;
        dispatch_after(
            dispatch_time(DISPATCH_TIME_NOW, (int64_t)(kControlsFirstPaintTimeoutSeconds * NSEC_PER_SEC)),
            dispatch_get_main_queue(), ^{
                [weakSelf failIfControlsHaveNotPainted];
            });
    }
    [_hostView setPostsFrameChangedNotifications:YES];
    [_hostView setPostsBoundsChangedNotifications:YES];

    _videoView = [[PlayerMetalView alloc] initWithFrame:_hostView.bounds];
    [_hostView addSubview:_videoView];

    _scriptHandler = [PlayerScriptHandler new];
    _scriptHandler.player = self;
    WKUserContentController *contentController = [WKUserContentController new];
    [contentController addScriptMessageHandler:_scriptHandler name:@"player"];

    useSrgbWindowColorSpace(_hostView.window);
    WKWebViewConfiguration *configuration = [WKWebViewConfiguration new];
    configuration.userContentController = contentController;
    _webView = [[PlayerControlsWebView alloc] initWithFrame:_hostView.bounds configuration:configuration];
    _webView.autoresizingMask = NSViewWidthSizable | NSViewHeightSizable;
    _webView.wantsLayer = YES;
    [_webView setValue:@NO forKey:@"drawsBackground"];
    [_hostView addSubview:_webView positioned:NSWindowAbove relativeTo:_videoView];
    if (_awaitingFirstPaint) {
        // The host is the window's AWT view, which also draws the app's own opening; only the
        // player's own views are held back.
        _videoView.alphaValue = 0.0;
        _webView.alphaValue = 0.0;
    }
    NSURL *controlsURL = [NSURL URLWithString:controlsUrl ?: @""];
    if (!controlsURL) {
        @throw [NSException exceptionWithName:@"PlayerBridgeError"
                                       reason:@"Invalid native player controls URL."
                                     userInfo:nil];
    }
    if (controlsURL.isFileURL) {
        [_webView loadFileURL:controlsURL allowingReadAccessToURL:[controlsURL URLByDeletingLastPathComponent]];
    } else {
        [_webView loadRequest:[NSURLRequest requestWithURL:controlsURL]];
    }
    [[NSNotificationCenter defaultCenter] addObserver:self
                                             selector:@selector(hostViewFrameDidChange:)
                                                 name:NSViewFrameDidChangeNotification
                                               object:_hostView];
    [[NSNotificationCenter defaultCenter] addObserver:self
                                             selector:@selector(hostViewBoundsDidChange:)
                                                 name:NSViewBoundsDidChangeNotification
                                               object:_hostView];
    [[NSNotificationCenter defaultCenter] addObserver:self
                                             selector:@selector(windowWillEnterFullScreen:)
                                                 name:NSWindowWillEnterFullScreenNotification
                                               object:nil];
    [[NSNotificationCenter defaultCenter] addObserver:self
                                             selector:@selector(windowDidEnterFullScreen:)
                                                 name:NSWindowDidEnterFullScreenNotification
                                               object:nil];
    [[NSNotificationCenter defaultCenter] addObserver:self
                                             selector:@selector(windowWillExitFullScreen:)
                                                 name:NSWindowWillExitFullScreenNotification
                                               object:nil];
    [[NSNotificationCenter defaultCenter] addObserver:self
                                             selector:@selector(windowDidExitFullScreen:)
                                                 name:NSWindowDidExitFullScreenNotification
                                               object:nil];
    __weak MpvWebPlayer *weakSelf = self;
    _mediaKeyMonitor = [NSEvent addLocalMonitorForEventsMatchingMask:NSEventMaskSystemDefined
                                                            handler:^NSEvent *(NSEvent *event) {
        MpvWebPlayer *strongSelf = weakSelf;
        if (!strongSelf || strongSelf->_isStaging) {
            return event;
        }
        return [strongSelf handleMediaKeyEvent:event];
    }];
    [self activateRemoteCommands];
    [self layoutNativeSubviews];
    dispatch_async(dispatch_get_main_queue(), ^{
        [self focusControlsWebViewIfNeeded];
    });

    [self startMpvWithSource:sourceUrl
                 headerLines:headerLines
                playWhenReady:playWhenReady
             initialPositionMs:initialPositionMs
              decoderPriority:decoderPriority];
    _timer = [NSTimer scheduledTimerWithTimeInterval:0.5
                                             target:self
                                           selector:@selector(syncControls)
                                           userInfo:nil
                                            repeats:YES];
    return self;
}

- (void)focusControlsWebViewIfNeeded {
    if (_isStaging) return;
    if (!_nativeControlsVisible) return;
    if (_didFocusControlsWebView || !_webView || !_webView.window) {
        return;
    }
    [self requestFocus];
}

- (void)requestFocus {
    if (_isStaging) return;
    if (!_webView || !_webView.window) {
        return;
    }
    _didFocusControlsWebView = YES;
    [_webView.window makeFirstResponder:_webView];
}

- (void)beginWindowDrag {
    // AppKit requires the original mouse event for performWindowDragWithEvent:;
    // the native view remains movable through the window manager on macOS.
}

- (void)reparentSurfaceToHostView:(NSView *)newHostView {
    if (!newHostView || !newHostView.window) return;
    [self endWindowTracking];
    if (_embeddedContainer && newHostView == _embeddedContainer.superview) newHostView = _embeddedContainer;
    NSView *oldHostView = _hostView;
    [[NSNotificationCenter defaultCenter] removeObserver:self
                                                      name:NSViewFrameDidChangeNotification
                                                    object:oldHostView];
    [[NSNotificationCenter defaultCenter] removeObserver:self
                                                      name:NSViewBoundsDidChangeNotification
                                                    object:oldHostView];
    [self revealAfterFirstPaintAnimated:NO];
    [_videoView removeFromSuperview];
    [_webView removeFromSuperview];
    _hostView = newHostView;
    _hostView.wantsLayer = YES;
    _hostView.layer.backgroundColor = NSColor.blackColor.CGColor;
    [_hostView setPostsFrameChangedNotifications:YES];
    [_hostView setPostsBoundsChangedNotifications:YES];
    [_hostView addSubview:_videoView];
    [_hostView addSubview:_webView positioned:NSWindowAbove relativeTo:_videoView];
    [[NSNotificationCenter defaultCenter] addObserver:self
                                             selector:@selector(hostViewFrameDidChange:)
                                                 name:NSViewFrameDidChangeNotification
                                               object:_hostView];
    [[NSNotificationCenter defaultCenter] addObserver:self
                                             selector:@selector(hostViewBoundsDidChange:)
                                                 name:NSViewBoundsDidChangeNotification
                                               object:_hostView];
    _didFocusControlsWebView = NO;
    // A reparent is a discrete move, not an animated resize. Without this reset the
    // size difference reads as a layout jump and holds the layer in resize mode for
    // the 1.25 s transition plus settle delay; while paused, nothing draws until then.
    _lastAppliedNativeLayoutBounds = NSZeroRect;
    _lastAppliedNativeLayoutWasLiveResize = NO;
    _lightweightResizeSettleUntil = 0.0;
    if (!_fullscreenTransitionActive) {
        [_videoView setFullscreenTransitionActive:NO];
    }
    [self layoutNativeSubviews];
    [_videoView updateMetalLayerLayout];
    [_videoView scheduleRenderUpdate];
    [self requestFocus];
}

- (void)adoptEmbeddedContainer:(NSView *)container {
    _embeddedContainer = container;
}

- (void)updateEmbeddedBounds:(const double *)bounds visible:(BOOL)visible {
    NSView *container = _embeddedContainer;
    NSView *parent = container.superview;
    if (!container || !parent) return;
    CGFloat width = fmax(0.0, bounds[2]);
    CGFloat height = fmax(0.0, bounds[3]);
    CGFloat y = parent.isFlipped ? bounds[1] : parent.bounds.size.height - bounds[1] - height;
    container.frame = NSMakeRect(bounds[0], y, width, height);
    container.hidden = !visible || width <= 1.0 || height <= 1.0;
    container.layer.cornerRadius = fmax(0.0, bounds[4]);
    if (_hostView == container) [self layoutNativeSubviews];
}

- (uint64_t)videoFrameSignature {
    if (!_mpv) return 0;
    const char *command[] = {"screenshot-raw", "video", NULL};
    mpv_node result = {};
    if (mpv_command_ret(_mpv, command, &result) < 0) return 0;
    uint64_t hash = 1469598103934665603ULL;
    uint64_t brightness = 0;
    mpv_byte_array *bytes = nullptr;
    int64_t width = 0, height = 0, stride = 0;
    if (result.format == MPV_FORMAT_NODE_MAP && result.u.list) {
        mpv_node_list *map = result.u.list;
        for (int i = 0; i < map->num; ++i) {
            const char *key = map->keys[i]; mpv_node value = map->values[i];
            if (!strcmp(key, "data") && value.format == MPV_FORMAT_BYTE_ARRAY) bytes = value.u.ba;
            if (!strcmp(key, "w") && value.format == MPV_FORMAT_INT64) width = value.u.int64;
            if (!strcmp(key, "h") && value.format == MPV_FORMAT_INT64) height = value.u.int64;
            if (!strcmp(key, "stride") && value.format == MPV_FORMAT_INT64) stride = value.u.int64;
        }
    }
    if (bytes && width > 0 && height > 0 && stride >= width * 3) {
        const unsigned char *pixels = (const unsigned char *)bytes->data;
        const int channels = stride >= width * 4 ? 4 : 3;
        const int64_t step = fmax(1, width * height / 4096);
        for (int64_t pixel = 0; pixel < width * height; pixel += step) {
            const int64_t offset = (pixel / width) * stride + (pixel % width) * channels;
            if ((uint64_t)(offset + 2) >= bytes->size) break;
            for (int c = 0; c < 3; ++c) {
                brightness += pixels[offset + c];
                hash = (hash ^ pixels[offset + c]) * 1099511628211ULL;
            }
        }
    }
    mpv_free_node_contents(&result);
    return brightness > 1000 ? hash : 0;
}

- (NSRect)embeddedFrame {
    return _embeddedContainer ? _embeddedContainer.frame : NSZeroRect;
}

- (BOOL)controlsOverlayAvailable {
    return _webView && !_webView.isHiddenOrHasHiddenAncestor && _webView.window
        && _webView.bounds.size.width > 0 && _webView.bounds.size.height > 0;
}

- (void)setNativeControlsVisible:(BOOL)visible {
    _nativeControlsVisible = visible;
    _webView.hidden = !visible;
}

- (void)layoutControlsWebViewToBounds:(NSRect)bounds immediate:(BOOL)immediate {
    if (!_webView) {
        return;
    }

    if (!NSEqualRects(_webView.frame, bounds)) {
        _webView.frame = bounds;
    }
    if (!immediate) {
        return;
    }

    [_webView setNeedsLayout:YES];
    [_webView layoutSubtreeIfNeeded];
    [_webView setNeedsDisplay:YES];

    NSTimeInterval now = NSDate.timeIntervalSinceReferenceDate;
    BOOL sizeChanged = !NSEqualSizes(_lastControlsViewportNudgeSize, bounds.size);
    if (!_controlsWebReady || !sizeChanged || now - _lastControlsViewportNudgeAt < 0.05) {
        return;
    }

    _lastControlsViewportNudgeSize = bounds.size;
    _lastControlsViewportNudgeAt = now;
    NSString *script = @"window.nuvioNativeViewportChanged ? window.nuvioNativeViewportChanged() : window.dispatchEvent(new Event('resize'));";
    [_webView evaluateJavaScript:script completionHandler:nil];
    [self scheduleControlsResizeEnded];
}

// The controls page hides PiP chrome between viewport-changed and resize-ended.
// Windows reports the end of its modal size loop; AppKit has no equivalent for
// programmatic and reparent-driven size changes, so close the pair once layout is quiet.
- (void)scheduleControlsResizeEnded {
    [_controlsResizeEndTimer invalidate];
    _controlsResizeEndTimer = [NSTimer scheduledTimerWithTimeInterval:0.25
                                                               target:self
                                                             selector:@selector(handleControlsResizeEndTimer:)
                                                             userInfo:nil
                                                              repeats:NO];
}

- (void)handleControlsResizeEndTimer:(NSTimer *)timer {
    _controlsResizeEndTimer = nil;
    if (!_webView) {
        return;
    }
    if (_windowTrackingMonitor && ([NSEvent pressedMouseButtons] & 1) == 0) {
        // Deactivation can swallow the mouse-up the monitor waits for.
        [self endWindowTracking];
    }
    if (_windowTrackingMonitor || [self isNativeLiveResize] || _fullscreenTransitionActive) {
        [self scheduleControlsResizeEnded];
        return;
    }
    NSString *script = @"window.nuvioNativeResizeEnded ? window.nuvioNativeResizeEnded() : document.getElementById('playerRoot')?.classList.remove('native-resizing');";
    [_webView evaluateJavaScript:script completionHandler:nil];
}

// The PiP window is a borderless AWT window, which AppKit neither moves nor resizes.
// The controls page detects the gesture and asks for it here while the button is
// still down; follow the mouse with a monitor so WebKit still sees the mouse-up.
- (void)beginWindowTrackingWithEdge:(NSInteger)edge {
    NSWindow *window = _hostView.window;
    if (!window || ([NSEvent pressedMouseButtons] & 1) == 0) {
        if (edge != 0) {
            [self scheduleControlsResizeEnded];
        }
        return;
    }
    [self endWindowTracking];
    _windowTrackingWindow = window;
    _windowTrackingEdge = edge;
    _windowTrackingStartMouse = [NSEvent mouseLocation];
    _windowTrackingStartFrame = window.frame;
    __weak MpvWebPlayer *weakSelf = self;
    __weak NSWindow *weakWindow = window;
    _windowTrackingMonitor = [NSEvent addLocalMonitorForEventsMatchingMask:NSEventMaskLeftMouseDragged | NSEventMaskLeftMouseUp
                                                                   handler:^NSEvent *(NSEvent *event) {
        MpvWebPlayer *player = weakSelf;
        if (!player) {
            return event;
        }
        if (event.window != weakWindow || event.type == NSEventTypeLeftMouseUp) {
            [player endWindowTracking];
        } else {
            [player trackWindowToMouse:[NSEvent mouseLocation]];
        }
        return event;
    }];
    if (edge != 0) {
        // Arm the lost-mouse-up check now; live layout does not schedule it.
        [self scheduleControlsResizeEnded];
    }
}

- (void)trackWindowToMouse:(NSPoint)mouse {
    NSWindow *window = _windowTrackingWindow;
    // Leaving PiP mid-gesture reparents the player; never apply PiP geometry elsewhere.
    if (!window || window != _hostView.window) {
        [self endWindowTracking];
        return;
    }
    CGFloat dx = mouse.x - _windowTrackingStartMouse.x;
    CGFloat dy = mouse.y - _windowTrackingStartMouse.y;
    NSRect start = _windowTrackingStartFrame;
    if (_windowTrackingEdge == 0) {
        [window setFrameOrigin:NSMakePoint(start.origin.x + dx, start.origin.y + dy)];
        return;
    }

    // Edge codes match Win32 hit tests: 10 left, 11 right, 12 top, 13 top-left,
    // 14 top-right, 15 bottom, 16 bottom-left, 17 bottom-right.
    NSInteger edge = _windowTrackingEdge;
    BOOL left = edge == 10 || edge == 13 || edge == 16;
    BOOL right = edge == 11 || edge == 14 || edge == 17;
    BOOL top = edge == 12 || edge == 13 || edge == 14;
    BOOL bottom = edge == 15 || edge == 16 || edge == 17;

    NSSize aspect = window.contentAspectRatio;
    float ratio = aspect.width > 0.0 && aspect.height > 0.0
        ? (float)(aspect.width / aspect.height)
        : (float)(start.size.width / MAX(start.size.height, 1.0));
    CGFloat widthDelta = left ? -dx : (right ? dx : 0.0);
    CGFloat heightDelta = top ? dy : (bottom ? -dy : 0.0);
    CGFloat width;
    if ((left || right) && (top || bottom)) {
        // Project the drag onto the aspect diagonal. Picking whichever axis moved
        // further flips between two sizes on diagonal drags, which reads as jitter.
        // Project the displacement, not the start size, whose height was truncated.
        CGFloat r = (CGFloat)ratio;
        width = start.size.width + (widthDelta * r * r + heightDelta * r) / (r * r + 1.0);
    } else if (left || right) {
        width = start.size.width + widthDelta;
    } else {
        width = (start.size.height + heightDelta) * ratio;
    }

    // Keep the edges opposite the drag fixed and stop the moving edges at the visible frame.
    NSRect visible = (window.screen ?: NSScreen.mainScreen).visibleFrame;
    if (visible.size.width > 0.0 && visible.size.height > 0.0) {
        CGFloat widthLimit = left ? NSMaxX(start) - NSMinX(visible) : NSMaxX(visible) - NSMinX(start);
        CGFloat heightLimit = top ? NSMaxY(visible) - NSMinY(start) : NSMaxY(start) - NSMinY(visible);
        CGFloat maxWidth = MIN(widthLimit, heightLimit * ratio);
        width = MIN(width, MAX(maxWidth, start.size.width));
    }
    NSSize minSize = window.minSize;
    width = floor(MAX(width, MAX(minSize.width, minSize.height * ratio)));
    // Match the PiP window's default bounds, (width / aspectRatio).toInt() in float.
    CGFloat height = MAX((CGFloat)(int)((float)width / ratio), minSize.height);

    CGFloat x = left ? NSMaxX(start) - width : NSMinX(start);
    CGFloat y = top ? NSMinY(start) : NSMaxY(start) - height;
    [window setFrame:NSMakeRect(x, y, width, height) display:YES];
}

- (void)endWindowTracking {
    if (!_windowTrackingMonitor) {
        return;
    }
    [NSEvent removeMonitor:_windowTrackingMonitor];
    _windowTrackingMonitor = nil;
    _windowTrackingWindow = nil;
    if (_windowTrackingEdge != 0) {
        _windowTrackingEdge = 0;
        // Leave resize mode through the same settle path as an AppKit live resize.
        [self layoutNativeSubviews];
        [self scheduleControlsResizeEnded];
    }
}

// AppKit only reports live resize for its own resize loop. Treat the PiP resize
// tracked above the same way so each step skips the full WebKit and synchronous
// GL layout, which cannot keep up with mouse-drag frame changes.
- (BOOL)isNativeLiveResize {
    return _hostView.inLiveResize
        || _hostView.window.inLiveResize
        || (_windowTrackingMonitor && _windowTrackingEdge != 0);
}

- (void)layoutNativeSubviews {
    if (!_hostView) {
        return;
    }
    NSRect bounds = _hostView.bounds;
    if (bounds.size.width <= 0.0 || bounds.size.height <= 0.0) {
        return;
    }

    NSTimeInterval now = NSDate.timeIntervalSinceReferenceDate;
    BOOL nativeLiveResize = [self isNativeLiveResize];
    BOOL wasResizeLikeLayout = _lastAppliedNativeLayoutWasLiveResize
        || _fullscreenTransitionActive
        || (_lightweightResizeSettleUntil > now);
    BOOL hasPreviousBounds = _lastAppliedNativeLayoutBounds.size.width > 1.0
        && _lastAppliedNativeLayoutBounds.size.height > 1.0;
    if (!_fullscreenTransitionActive && !nativeLiveResize && hasPreviousBounds && !NSEqualRects(bounds, _lastAppliedNativeLayoutBounds)) {
        double previousArea = _lastAppliedNativeLayoutBounds.size.width * _lastAppliedNativeLayoutBounds.size.height;
        double currentArea = bounds.size.width * bounds.size.height;
        double areaRatio = previousArea > 1.0 ? currentArea / previousArea : 1.0;
        CGFloat widthDelta = fabs(bounds.size.width - _lastAppliedNativeLayoutBounds.size.width);
        CGFloat heightDelta = fabs(bounds.size.height - _lastAppliedNativeLayoutBounds.size.height);
        if (areaRatio > 1.75 || areaRatio < 0.60 || widthDelta > 480.0 || heightDelta > 320.0) {
            [self activateFullscreenTransitionWithReason:@"layout-jump"];
        }
    }

    BOOL liveResize = nativeLiveResize || _fullscreenTransitionActive;
    BOOL settlingFromResize = !liveResize && wasResizeLikeLayout;
    if (liveResize
        && _lastAppliedNativeLayoutWasLiveResize
        && NSEqualRects(bounds, _lastAppliedNativeLayoutBounds)) {
        return;
    }
    if (liveResize || settlingFromResize) {
        _lightweightResizeSettleUntil = now + 0.45;
    }
    _lastAppliedNativeLayoutBounds = bounds;
    _lastAppliedNativeLayoutWasLiveResize = liveResize;

    [CATransaction begin];
    [CATransaction setDisableActions:YES];
    if (_videoView) {
        if (liveResize || settlingFromResize) {
            [_videoView setFullscreenTransitionActive:YES];
        }
        if (!NSEqualRects(_videoView.frame, bounds)) {
            _videoView.frame = bounds;
        }
        if (!liveResize && !settlingFromResize) {
            [_videoView setNeedsLayout:YES];
            [_videoView layoutSubtreeIfNeeded];
            [_videoView updateMetalLayerLayout];
        }
    }
    if (_webView) {
        BOOL immediateControlsLayout = _fullscreenTransitionActive || settlingFromResize || (!liveResize && !settlingFromResize);
        [self layoutControlsWebViewToBounds:bounds immediate:immediateControlsLayout];
    }
    [CATransaction commit];

    if (liveResize || settlingFromResize) {
        // The resize-mode layer only draws when asked. A paused player gets no
        // mpv frame callbacks, so redraw the current frame at the new size here.
        [_videoView scheduleRenderUpdate];
        if (_mpv) {
            [self schedulePostResizeRefreshWithReason:liveResize ? @"live-layout" : @"settle-layout"];
        }
        return;
    }

    CGSize currentDrawableSize = _videoView ? [_videoView drawableSize] : CGSizeZero;
    NSString *resizeKey = [NSString stringWithFormat:
        @"%@:%@:%@:%@",
        diagnosticRect(bounds),
        _videoView ? diagnosticRect(_videoView.frame) : @"none",
        _webView ? diagnosticRect(_webView.frame) : @"none",
        diagnosticSize(currentDrawableSize)
    ];
    if (!_lastResizeRefreshKey || ![_lastResizeRefreshKey isEqualToString:resizeKey]) {
        _lastResizeRefreshKey = resizeKey;
        if (_mpv) {
            [self schedulePostResizeRefreshWithReason:@"layout"];
        }
    }
}

- (void)hostViewFrameDidChange:(NSNotification *)notification {
    [self layoutNativeSubviews];
}

- (void)hostViewBoundsDidChange:(NSNotification *)notification {
    [self layoutNativeSubviews];
}

- (BOOL)notificationBelongsToHostWindow:(NSNotification *)notification {
    NSWindow *window = [notification.object isKindOfClass:[NSWindow class]] ? (NSWindow *)notification.object : nil;
    return window && _hostView.window && window == _hostView.window;
}

- (void)windowWillEnterFullScreen:(NSNotification *)notification {
    if (![self notificationBelongsToHostWindow:notification]) {
        return;
    }
    [self beginFullscreenTransitionWithReason:@"will-enter-fullscreen"];
}

- (void)windowDidEnterFullScreen:(NSNotification *)notification {
    if (![self notificationBelongsToHostWindow:notification]) {
        return;
    }
    [self finishFullscreenTransitionWithReason:@"did-enter-fullscreen"];
}

- (void)windowWillExitFullScreen:(NSNotification *)notification {
    if (![self notificationBelongsToHostWindow:notification]) {
        return;
    }
    [self beginFullscreenTransitionWithReason:@"will-exit-fullscreen"];
}

- (void)windowDidExitFullScreen:(NSNotification *)notification {
    if (![self notificationBelongsToHostWindow:notification]) {
        return;
    }
    [self finishFullscreenTransitionWithReason:@"did-exit-fullscreen"];
}

- (void)activateFullscreenTransitionWithReason:(NSString *)reason {
    _fullscreenTransitionActive = YES;
    [_fullscreenTransitionTimer invalidate];
    [_videoView setFullscreenTransitionActive:YES];
    _fullscreenTransitionTimer = [NSTimer scheduledTimerWithTimeInterval:1.25
                                                                  target:self
                                                                selector:@selector(handleFullscreenTransitionTimer:)
                                                                userInfo:reason ?: @"unknown"
                                                                 repeats:NO];
}

- (void)beginFullscreenTransitionWithReason:(NSString *)reason {
    [self activateFullscreenTransitionWithReason:reason];
    [self layoutNativeSubviews];
}

- (void)finishFullscreenTransitionWithReason:(NSString *)reason {
    if (!_fullscreenTransitionActive && !_fullscreenTransitionTimer) {
        return;
    }
    [_fullscreenTransitionTimer invalidate];
    _fullscreenTransitionTimer = nil;
    _fullscreenTransitionActive = NO;
    [self layoutNativeSubviews];
    [_resizeSettleTimer invalidate];
    _resizeSettleTimer = nil;
    if (_mpv) {
        NSString *refreshReason = [NSString stringWithFormat:@"fullscreen/%@", reason ?: @"unknown"];
        [self schedulePostResizeRefreshWithReason:refreshReason];
    }
}

- (void)handleFullscreenTransitionTimer:(NSTimer *)timer {
    [self finishFullscreenTransitionWithReason:[NSString stringWithFormat:@"timer/%@", timer.userInfo ?: @"unknown"]];
}

- (void)schedulePostResizeRefreshWithReason:(NSString *)reason {
    if (!_mpv || !_videoView) {
        return;
    }
    [_resizeSettleTimer invalidate];
    _resizeSettleTimer = [NSTimer scheduledTimerWithTimeInterval:0.35
                                                          target:self
                                                        selector:@selector(handleResizeSettleTimer:)
                                                        userInfo:reason ?: @"unknown"
                                                         repeats:NO];
}

- (void)handleResizeSettleTimer:(NSTimer *)timer {
    _resizeSettleTimer = nil;
    if (!_mpv || !_videoView) {
        return;
    }
    if ([self isNativeLiveResize] || _fullscreenTransitionActive) {
        [self schedulePostResizeRefreshWithReason:timer.userInfo ?: @"unknown"];
        return;
    }
    _lightweightResizeSettleUntil = 0.0;
    [self layoutControlsWebViewToBounds:_hostView.bounds immediate:YES];
    [_videoView setFullscreenTransitionActive:NO];
    [_videoView updateMetalLayerLayout];
    NSString *reason = [NSString stringWithFormat:@"resize-settled/%@", timer.userInfo ?: @"unknown"];
    [self configureHdrForCurrentScreenWithReason:reason force:NO];
}

- (void)startMpvWithSource:(NSString *)sourceUrl
               headerLines:(NSArray<NSString *> *)headerLines
              playWhenReady:(BOOL)playWhenReady
           initialPositionMs:(long long)initialPositionMs
            decoderPriority:(int)decoderPriority {
    // libmpv requires LC_NUMERIC=C: non-"C" locales that use comma decimals
    // make mpv_create fail. The JVM formats numbers through java.util.Locale,
    // so this C-level change does not affect Java number formatting.
    if (setlocale(LC_NUMERIC, "C") == nullptr) {
        @throw [NSException exceptionWithName:@"PlayerBridgeError"
                                       reason:@"setlocale(LC_NUMERIC, \"C\") failed"
                                     userInfo:nil];
    }
    _mpv = mpv_create();
    if (!_mpv) {
        @throw [NSException exceptionWithName:@"PlayerBridgeError"
                                       reason:@"mpv_create failed"
                                     userInfo:nil];
    }
    _initialStartSeconds = initialPositionMs > 0 ? (double)initialPositionMs / 1000.0 : 0.0;

    setMpvOptionString(_mpv, "config", "no");
    setMpvOptionString(_mpv, "osc", "no");
    setMpvOptionString(_mpv, "input-default-bindings", "yes");
    setMpvOptionString(_mpv, "input-vo-keyboard", "no");
    setMpvOptionString(_mpv, "keep-open", "yes");
    setMpvOptionString(_mpv, "volume-max", "200");
    setMpvOptionString(_mpv, "vo", "libmpv");
    installAudioStartLead();
    setMpvOptionString(_mpv, "ao", "avfoundation,coreaudio,");
    setMpvOptionString(_mpv, "audio-channels", "auto");
    setMpvOptionString(_mpv, "hwdec", "auto");
    setMpvOptionString(_mpv, "gpu-hwdec-interop", "auto");
    if (decoderPriority == 0) {
        setMpvOptionString(_mpv, "vd-lavc-software-fallback", "no");
    } else if (decoderPriority == 2) {
        setMpvOptionString(_mpv, "hwdec", "no");
        setMpvOptionString(_mpv, "vd-lavc-software-fallback", "yes");
    } else {
        setMpvOptionString(_mpv, "vd-lavc-software-fallback", "yes");
    }
    setMpvOptionString(_mpv, "vd-lavc-threads", "0");
    setMpvOptionString(_mpv, "target-colorspace-hint", "yes");
    setMpvOptionString(_mpv, "target-colorspace-hint-mode", "source");
    setMpvOptionString(_mpv, "target-colorspace-hint-strict", "no");
    setMpvOptionString(_mpv, "tone-mapping", "auto");
    setMpvOptionString(_mpv, "hdr-compute-peak", "no");
    setMpvOptionString(_mpv, "dither-depth", "auto");
    setMpvOptionString(_mpv, "demuxer-max-bytes", "150MiB");
    if (_isStaging) {
        setMpvOptionString(_mpv, "cache", "yes");
        setMpvOptionString(_mpv, "cache-secs", "10");
    }
    NSString *scheme = [NSURLComponents componentsWithString:sourceUrl].scheme.lowercaseString;
    if ([scheme isEqualToString:@"http"] || [scheme isEqualToString:@"https"]) {
        // A subtitle change can reread media from roughly 11 seconds back.
        // Limit read-ahead so it doesn't evict those bytes from the stream buffer.
        setMpvOptionString(_mpv, "stream-buffer-size", "64MiB");
        setMpvOptionString(_mpv, "cache-secs", "8");
        // Read Matroska's seek index on open. Deferring this until the first
        // track switch jumps to the end of the file and drops the stream buffer.
        setMpvOptionString(_mpv, "demuxer-mkv-probe-video-duration", "yes");
    }
    setMpvOptionString(
        _mpv,
        "stream-lavf-o",
        "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_on_http_error=%23%408,429,500,502,503,504,reconnect_delay_max=15"
    );

    if (headerLines.count > 0) {
        NSMutableArray *escaped = [NSMutableArray arrayWithCapacity:headerLines.count];
        for (NSString *line in headerLines) {
            NSString *esc = [[line stringByReplacingOccurrencesOfString:@"\\" withString:@"\\\\"]
                             stringByReplacingOccurrencesOfString:@"," withString:@"\\,"];
            [escaped addObject:esc];
        }
        NSString *headers = [escaped componentsJoinedByString:@","];
        setMpvOptionString(_mpv, "http-header-fields", headers.UTF8String);
    }

    int initResult = mpv_initialize(_mpv);
    if (initResult < 0) {
        NSString *reason = [NSString stringWithFormat:@"mpv_initialize failed: %s", mpv_error_string(initResult)];
        @throw [NSException exceptionWithName:@"PlayerBridgeError" reason:reason userInfo:nil];
    }
    [self startMpvEventDrain];

    NSString *renderError = nil;
    if (![_videoView createMpvRenderContext:_mpv error:&renderError]) {
        NSString *reason = renderError ?: @"mpv render context failed";
        @throw [NSException exceptionWithName:@"PlayerBridgeError" reason:reason userInfo:nil];
    }

    BOOL holdStart = playWhenReady && !_isStaging;
    if (holdStart) {
        // Paused before the load: mpv decodes and shows the first frame, then waits for the page.
        _startFrameReady.store(false);
        _startHeld.store(true);
        int pauseFlag = 1;
        mpv_set_property(_mpv, "pause", MPV_FORMAT_FLAG, &pauseFlag);
        _cachedPaused.store(false);
    }

    std::vector<const char *> command = {"loadfile", sourceUrl.UTF8String};
    std::string loadOptions;
    if (initialPositionMs > 0) {
        char startBuffer[64];
        snprintf(startBuffer, sizeof(startBuffer), "start=%.3f", (double)initialPositionMs / 1000.0);
        loadOptions = startBuffer;
        command.push_back("replace");
        command.push_back("-1");
        command.push_back(loadOptions.c_str());
    }
    command.push_back(NULL);
    int commandResult = mpv_command(_mpv, command.data());
    if (commandResult < 0) {
        NSString *reason = [NSString stringWithFormat:@"mpv loadfile failed: %s", mpv_error_string(commandResult)];
        @throw [NSException exceptionWithName:@"PlayerBridgeError" reason:reason userInfo:nil];
    }

    if (!holdStart) [self setPaused:!playWhenReady];
}

// The page has let its opening go (or the hold timed out): start sound and picture together.
// Waits for the video view to be revealed, so the first frame is never behind a transparent view.
- (void)releaseStartHold {
    if (!_startHeld.load()) return;
    if (_videoView && _videoView.alphaValue < 1.0) {
        _startReleaseAfterReveal = YES;
        return;
    }
    _startReleaseAfterReveal = NO;
    if (!_startFrameReady.load()) {
        // A seek made while held (the start settling its audio chain) is still decoding: start
        // when its frame is up, or the picture races to catch up with the sound (NUVIO-BUG-57).
        _startReleaseAfterFrame = YES;
        return;
    }
    _startReleaseAfterFrame = NO;
    _startHeld.store(false);
    if (!_mpv) return;
    // The audio output starts with this unpause: let its first samples queue before its clock runs.
    gAudioStartLeadArmed.store(_aoIsAvfoundation.load());
    int flag = 0;
    mpv_set_property(_mpv, "pause", MPV_FORMAT_FLAG, &flag);
    _cachedPaused.store(false);
    [self syncControls];
}

- (void)releasePendingStartHoldAfterReveal {
    if (_startReleaseAfterReveal) [self releaseStartHold];
}

- (void)syncControls {
    if (!_webView || !_mpv) {
        return;
    }
    [self layoutNativeSubviews];
    [self focusControlsWebViewIfNeeded];
    if (_controlsSyncInFlight || !_mpvEventQueue) {
        return;
    }
    _controlsSyncInFlight = YES;

    mpv_handle *mpv = _mpv;
    dispatch_async(_mpvEventQueue, ^{
        @autoreleasepool {
            if (self->_mpv != mpv) {
                dispatch_async(dispatch_get_main_queue(), ^{
                    self->_controlsSyncInFlight = NO;
                });
                return;
            }

            uint64_t positionGeneration = [self cachedPositionGeneration];
            double duration = [self doubleProperty:"duration" fallback:0.0];
            double position = [self doubleProperty:"time-pos" fallback:0.0];
            double positionReadAt = CACurrentMediaTime();
            double volumeLevel = [self volume];
            double cacheAhead = [self cacheAheadSecondsForPosition:position];
            double bufferedPosition = (double)([self bufferedPositionMs] / 1000.0);
            BOOL startHeld = self->_startHeld.load();
            // mpv's own pause holds the start; the app and page still see a starting player.
            BOOL paused = startHeld ? NO : [self rawIsPaused];
            BOOL ended = [self rawIsEnded];
            BOOL loading = [self rawLoadingWithPaused:paused ended:ended duration:duration];
            // The app sees the held start as ready and sets up its audio. The page keeps its opening until that is done.
            if (startHeld && !self->_startConfigured.load()
                && [[self stringProperty:kStartConfiguredProperty fallback:@""] containsString:@"yes"]) { // mpv returns user-data as JSON: "yes" in quotes
                self->_startConfigured.store(true);
            }
            BOOL startSetupPending = startHeld && !loading && !self->_startConfigured.load()
                && CACurrentMediaTime() - self->_startFrameReadyAt.load() < kStartConfigureTimeoutSeconds;
            double speed = [self rawSpeed];
            NSString *audioTracks = [self audioTracksJson] ?: @"[]";
            NSString *subtitleTracks = [self subtitleTracksJson] ?: @"[]";
            NSString *mediaTitle = [self stringProperty:"media-title" fallback:@""];
            NSString *gamma = [[self stringProperty:"video-params/gamma" fallback:@""] lowercaseString];
            NSString *primaries = [[self stringProperty:"video-params/primaries" fallback:@""] lowercaseString];
            [self updateCachedDuration:duration
                              position:position
                        positionReadAt:positionReadAt
                    positionGeneration:positionGeneration
                            cacheAhead:cacheAhead
                                paused:paused
                                 loading:loading
                                   ended:ended
                                   speed:speed];

            BOOL startHoldTimedOut = startHeld && self->_startFrameReady.load()
                && CACurrentMediaTime() - self->_startFrameReadyAt.load() >= kStartHoldReleaseTimeoutSeconds;

            dispatch_async(dispatch_get_main_queue(), ^{
                self->_controlsSyncInFlight = NO;
                if (!self->_webView || self->_mpv != mpv) {
                    return;
                }
                if (startHoldTimedOut) {
                    [self releaseStartHold];
                }
                [self applyHdrForPolledGamma:gamma primaries:primaries reason:@"sync" force:NO];
                [self updateNowPlayingWithTitle:mediaTitle
                                       duration:duration
                                       position:position
                                         paused:paused
                                          speed:speed];
                NSString *script = [NSString stringWithFormat:
                    @"window.playerUpdate({duration:%0.3f,position:%0.3f,bufferedPosition:%0.3f,volumeLevel:%0.3f,paused:%@,loading:%@,startHeld:%@,audioStartLeadMs:%d,audioTracks:%@,subtitleTracks:%@})",
                    duration,
                    position,
                    bufferedPosition,
                    volumeLevel,
                    paused ? @"true" : @"false",
                    loading || startSetupPending ? @"true" : @"false",
                    startHeld && self->_startHeld.load() ? @"true" : @"false",
                    self->_aoIsAvfoundation.load() ? (int)llround(kAudioStartLeadSeconds * 1000.0) : 0,
                    audioTracks,
                    subtitleTracks];
                [self->_webView evaluateJavaScript:script completionHandler:nil];
            });
        }
    });
}

- (void)configureHdrForCurrentScreenIfNeeded {
    [self configureHdrForCurrentScreenWithReason:@"legacy" force:NO];
}

- (void)configureHdrForCurrentScreenWithReason:(NSString *)reason force:(BOOL)force {
    if (!_mpv || !_videoView) {
        return;
    }
    NSString *gamma = [[self stringProperty:"video-params/gamma" fallback:@""] lowercaseString];
    NSString *primaries = [[self stringProperty:"video-params/primaries" fallback:@""] lowercaseString];
    if (gamma.length == 0 && primaries.length == 0) {
        return;
    }

    BOOL isPq = [gamma containsString:@"pq"]
        || [gamma containsString:@"2084"]
        || [gamma containsString:@"st2084"];
    BOOL isHlg = [gamma containsString:@"hlg"];
    double edrMax = [_videoView edrMax];
    double screenPeak = [_videoView hdrTargetPeakNits];
    BOOL hdrDetected = (isPq || isHlg) && edrMax > 1.0;
    NSString *targetPrimaries = hdrDetected && primaries.length > 0 ? primaries : @"auto";
    NSString *stateKey = [NSString stringWithFormat:
        @"%@:%@:%@:%0.2f:%0.0f",
        hdrDetected ? @"native-opengl-edr" : @"sdr",
        gamma ?: @"",
        targetPrimaries,
        edrMax,
        screenPeak
    ];
    if (!force && _lastConfiguredHdrKey && [_lastConfiguredHdrKey isEqualToString:stateKey]) {
        return;
    }
    _lastConfiguredHdrKey = stateKey;

    double targetPeakNits = normalizedHdrMetadataMaxNits(screenPeak);
    [_videoView configureExtendedDynamicRange:hdrDetected primaries:targetPrimaries targetPeakNits:targetPeakNits];
    NSString *targetTransfer = hdrDetected ? @"pq" : @"auto";
    NSString *toneMapping = hdrDetected ? @"" : @"auto";
    NSString *targetPeak = hdrDetected ? [NSString stringWithFormat:@"%.0f", targetPeakNits] : @"auto";
    [self setStringProperty:"target-colorspace-hint" value:@"yes"];
    [self setStringProperty:"target-colorspace-hint-mode" value:hdrDetected ? @"source" : @"target"];
    [self setStringProperty:"target-colorspace-hint-strict" value:@"no"];
    [self setStringProperty:"tone-mapping" value:toneMapping];
    [self setStringProperty:"hdr-compute-peak" value:@"no"];
    [self setStringProperty:"target-prim" value:targetPrimaries];
    [self setStringProperty:"target-trc" value:targetTransfer];
    [self setStringProperty:"target-peak" value:targetPeak];
}

- (void)applyHdrForPolledGamma:(NSString *)gamma primaries:(NSString *)primaries reason:(NSString *)reason force:(BOOL)force {
    if (!_mpv || !_videoView) {
        return;
    }
    NSString *normalizedGamma = [[gamma ?: @"" lowercaseString] stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet];
    NSString *normalizedPrimaries = [[primaries ?: @"" lowercaseString] stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet];
    if (normalizedGamma.length == 0 && normalizedPrimaries.length == 0) {
        return;
    }

    BOOL isPq = [normalizedGamma containsString:@"pq"]
        || [normalizedGamma containsString:@"2084"]
        || [normalizedGamma containsString:@"st2084"];
    BOOL isHlg = [normalizedGamma containsString:@"hlg"];
    double edrMax = [_videoView edrMax];
    double screenPeak = [_videoView hdrTargetPeakNits];
    BOOL hdrDetected = (isPq || isHlg) && edrMax > 1.0;
    NSString *targetPrimaries = hdrDetected && normalizedPrimaries.length > 0 ? normalizedPrimaries : @"auto";
    NSString *stateKey = [NSString stringWithFormat:
        @"%@:%@:%@:%0.2f:%0.0f",
        hdrDetected ? @"native-opengl-edr" : @"sdr",
        normalizedGamma ?: @"",
        targetPrimaries,
        edrMax,
        screenPeak
    ];
    if (!force && _lastConfiguredHdrKey && [_lastConfiguredHdrKey isEqualToString:stateKey]) {
        return;
    }
    _lastConfiguredHdrKey = stateKey;

    double targetPeakNits = normalizedHdrMetadataMaxNits(screenPeak);
    [_videoView configureExtendedDynamicRange:hdrDetected primaries:targetPrimaries targetPeakNits:targetPeakNits];

    NSString *targetTransfer = hdrDetected ? @"pq" : @"auto";
    NSString *toneMapping = hdrDetected ? @"" : @"auto";
    NSString *targetPeak = hdrDetected ? [NSString stringWithFormat:@"%.0f", targetPeakNits] : @"auto";
    mpv_handle *mpv = _mpv;
    dispatch_queue_t queue = _mpvEventQueue;
    if (queue) {
        dispatch_async(queue, ^{
            if (self->_mpv != mpv) {
                return;
            }
            mpv_set_property_string(mpv, "target-colorspace-hint", "yes");
            mpv_set_property_string(mpv, "target-colorspace-hint-mode", hdrDetected ? "source" : "target");
            mpv_set_property_string(mpv, "target-colorspace-hint-strict", "no");
            mpv_set_property_string(mpv, "tone-mapping", toneMapping.UTF8String);
            mpv_set_property_string(mpv, "hdr-compute-peak", "no");
            mpv_set_property_string(mpv, "target-prim", targetPrimaries.UTF8String);
            mpv_set_property_string(mpv, "target-trc", targetTransfer.UTF8String);
            mpv_set_property_string(mpv, "target-peak", targetPeak.UTF8String);
        });
    }
}

- (JNIEnv *)jniEnvDidAttach:(BOOL *)didAttach {
    if (didAttach) {
        *didAttach = NO;
    }
    if (!_javaVm) {
        return nullptr;
    }

    JNIEnv *env = nullptr;
    jint status = _javaVm->GetEnv((void **)&env, JNI_VERSION_1_6);
    if (status == JNI_OK) {
        return env;
    }
    if (status != JNI_EDETACHED) {
        return nullptr;
    }
    if (_javaVm->AttachCurrentThread((void **)&env, nullptr) != JNI_OK) {
        return nullptr;
    }
    if (didAttach) {
        *didAttach = YES;
    }
    return env;
}

- (void)sendPlayerEvent:(NSString *)type value:(double)value {
    if (!_eventSink || !_eventMethod) {
        return;
    }

    BOOL didAttach = NO;
    JNIEnv *env = [self jniEnvDidAttach:&didAttach];
    if (!env) {
        return;
    }

    jstring eventType = env->NewStringUTF(type.UTF8String);
    env->CallVoidMethod(_eventSink, _eventMethod, eventType, (jdouble)value);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
    }
    if (eventType) {
        env->DeleteLocalRef(eventType);
    }
    if (didAttach) {
        _javaVm->DetachCurrentThread();
    }
}

- (void)updateControlsJson:(NSString *)controlsJson {
    if (!_webView) {
        return;
    }
    if (!controlsJson) {
        return;
    }
    _pendingControlsJson = [controlsJson copy];
    [self flushPendingControlsJsonIfReady];
}

// Small page calls (e.g. seek-bar thumbnails) that must not replace the
// coalesced controls payload. Dropped until the page is ready.
- (void)evaluateControlsScript:(NSString *)script {
    if (!_webView || !_controlsWebReady || script.length == 0) return;
    [_webView evaluateJavaScript:script completionHandler:nil];
}

- (void)flushPendingControlsJsonIfReady {
    if (!_webView || !_pendingControlsJson) {
        return;
    }
    if (!_controlsWebReady) {
        return;
    }
    NSString *controlsJson = [_pendingControlsJson copy];
    NSString *jsonString = javaScriptStringLiteral(controlsJson);
    NSString *script = [NSString stringWithFormat:
        @"(function(){if(!window.playerControls)return 'missing';window.playerControls(JSON.parse(%@));return 'applied';})()",
        jsonString];
    [_webView evaluateJavaScript:script completionHandler:^(id _Nullable jsResult, NSError * _Nullable error) {
        if (error) {
            if (!_didLogControlsError) {
                _didLogControlsError = YES;
                NSLog(@"Nuvio player controls failed: %@ (line %@)",
                      error.userInfo[@"WKJavaScriptExceptionMessage"] ?: error.localizedDescription,
                      error.userInfo[@"WKJavaScriptExceptionLineNumber"] ?: @"unknown");
            }
            return;
        }
        NSString *resultText = [jsResult isKindOfClass:[NSString class]] ? (NSString *)jsResult : @"unknown";
        if ([resultText isEqualToString:@"missing"]) {
            _controlsWebReady = NO;
            return;
        }
        if (_pendingControlsJson && [_pendingControlsJson isEqualToString:controlsJson]) {
            _pendingControlsJson = nil;
        }
    }];
}

- (void)failIfControlsHaveNotPainted {
    if (!_awaitingFirstPaint) return;
    _awaitingFirstPaint = NO;
    // Keep the host small so Compose can show its playback error. A late firstPaint must not
    // expand the native surface over that error or expose an unpainted controls page.
    _startHeld.store(false);
    _startReleaseAfterReveal = NO;
    _startReleaseAfterFrame = NO;
    if (_mpv) {
        int pause = 1;
        mpv_set_property_async(_mpv, 0, "pause", MPV_FORMAT_FLAG, &pause);
        _cachedPaused.store(true);
    }
    [self sendPlayerEvent:@"nativeOpeningTimedOut" value:0];
}

- (void)revealAfterFirstPaintAnimated:(BOOL)animated {
    if (!_awaitingFirstPaint) return;
    _awaitingFirstPaint = NO;
    NSView *videoView = _videoView;
    NSView *webView = _webView;
    if (!animated) {
        videoView.alphaValue = 1.0;
        webView.alphaValue = 1.0;
        [self releasePendingStartHoldAfterReveal];
        return;
    }
    // Only the page fades: its opening is opaque, and fading the black video view in with it
    // dimmed the screen for a moment (the two half-transparent layers over the app's opening).
    // Compose keeps its own opening visible (the AWT host canvas stays tiny) until
    // "nativeOpeningPainted" arrives, so it is sent once the page is fully opaque: sent at the
    // start of the fade, the black host grew over the app's opening under a still-transparent page
    // and the screen dipped dark for ~100 ms.
    __weak MpvWebPlayer *weakSelf = self;
    [NSAnimationContext runAnimationGroup:^(NSAnimationContext *context) {
        context.duration = 0.25;
        context.timingFunction = [CAMediaTimingFunction functionWithName:kCAMediaTimingFunctionEaseOut];
        webView.animator.alphaValue = 1.0;
    } completionHandler:^{
        videoView.alphaValue = 1.0;
        [weakSelf sendPlayerEvent:@"nativeOpeningPainted" value:0];
        [weakSelf releasePendingStartHoldAfterReveal];
    }];
}

- (void)setStaging:(BOOL)staging {
    if (staging) {
        [self deactivateRemoteCommands];
        _isStaging = YES;
    } else {
        _isStaging = NO;
        [self activateRemoteCommands];
        // A promoted staging player was never held back; let Compose drop its opening too.
        [self sendPlayerEvent:@"nativeOpeningPainted" value:0];
    }
}

- (void)shutdown {
    [self revealAfterFirstPaintAnimated:NO];
    [[NSNotificationCenter defaultCenter] removeObserver:self];
    [_timer invalidate];
    _timer = nil;
    [_resizeSettleTimer invalidate];
    _resizeSettleTimer = nil;
    [_fullscreenTransitionTimer invalidate];
    _fullscreenTransitionTimer = nil;
    [_controlsResizeEndTimer invalidate];
    _controlsResizeEndTimer = nil;
    [self endWindowTracking];
    if (_mediaKeyMonitor) {
        [NSEvent removeMonitor:_mediaKeyMonitor];
        _mediaKeyMonitor = nil;
    }
    [self deactivateRemoteCommands];
    _controlsWebReady = NO;
    _pendingControlsJson = nil;
    if (_mpvEventQueue) {
        dispatch_sync(_mpvEventQueue, ^{});
    }
    [self stopMpvEventDrain];
    [_videoView destroyMpvRenderContext];
    if (_mpv) {
        mpv_terminate_destroy(_mpv);
        _mpv = NULL;
    }
    [_webView.configuration.userContentController removeScriptMessageHandlerForName:@"player"];
    [_webView removeFromSuperview];
    [_videoView removeFromSuperview];
    _webView = nil;
    _videoView = nil;
    [_embeddedContainer removeFromSuperview];
    _embeddedContainer = nil;
    _scriptHandler = nil;
    if (_eventSink) {
        BOOL didAttach = NO;
        JNIEnv *env = [self jniEnvDidAttach:&didAttach];
        if (env) {
            env->DeleteGlobalRef(_eventSink);
        }
        if (didAttach) {
            _javaVm->DetachCurrentThread();
        }
        _eventSink = nullptr;
    }
    _eventMethod = nullptr;
    _javaVm = nullptr;
}

- (void)setPaused:(BOOL)paused {
    if (!_mpv) return;
    if (_startHeld.load()) {
        // A held start is already going to play: a play request (the app repeats its intent when
        // its state changes) must not start the sound under the opening. Only a pause ends the hold.
        if (!paused) return;
        _startHeld.store(false);
        _startReleaseAfterReveal = NO;
        _startReleaseAfterFrame = NO;
    }
    int flag = paused ? 1 : 0;
    mpv_set_property(_mpv, "pause", MPV_FORMAT_FLAG, &flag);
    [self storeCachedPosition:[self estimatedPositionSeconds] at:CACurrentMediaTime()];
    _cachedPaused.store(paused);
}

- (BOOL)isPaused {
    return _cachedPaused.load();
}

- (int64_t)renderedFrameCount {
    return _videoView ? [_videoView renderedFrameCount] : 0;
}

- (BOOL)rawIsPaused {
    if (!_mpv) return _cachedPaused.load();
    int flag = 1;
    mpv_get_property(_mpv, "pause", MPV_FORMAT_FLAG, &flag);
    return flag != 0;
}

// A seek during playback stops and restarts the audio output's clock the way the start does,
// and lost the first 0.1 to 0.2 s at the new position the same way: measured with
// scripts/tests/seek-sound.sh, the first sound heard was always the tone of 0.1 s after the target
// (NUVIO-BUG-52). Arm the same lead for it. A held or paused player starts its output later, from
// releaseStartHold or an unpause, so it is not armed here.
- (void)armAudioStartLeadForSeek {
    if (_aoIsAvfoundation.load() && !_startHeld.load() && !_cachedPaused.load()) gAudioStartLeadArmed.store(true);
}

- (void)seekToMilliseconds:(long long)positionMs {
    if (!_mpv) return;
    std::string seconds = std::to_string((double)positionMs / 1000.0);
    if (_startHeld.load()) _startFrameReady.store(false);
    [self armAudioStartLeadForSeek];
    const char *command[] = {"seek", seconds.c_str(), "absolute+exact", NULL};
    mpv_command(_mpv, command);
    [self storeCachedPosition:(double)positionMs / 1000.0 at:CACurrentMediaTime()];
}

- (void)seekByMilliseconds:(long long)offsetMs {
    if (!_mpv) return;
    std::string seconds = std::to_string((double)offsetMs / 1000.0);
    if (_startHeld.load()) _startFrameReady.store(false);
    [self armAudioStartLeadForSeek];
    const char *command[] = {"seek", seconds.c_str(), "relative+exact", NULL};
    mpv_command(_mpv, command);
    [self storeCachedPosition:[self estimatedPositionSeconds] + ((double)offsetMs / 1000.0) at:CACurrentMediaTime()];
}

- (void)setSpeed:(double)speed {
    if (!_mpv) return;
    double clamped = fmax(0.25, fmin(4.0, speed));
    mpv_set_property(_mpv, "speed", MPV_FORMAT_DOUBLE, &clamped);
    [self storeCachedPosition:[self estimatedPositionSeconds] at:CACurrentMediaTime()];
    _cachedSpeed.store(clamped);
}

- (double)speed {
    return _cachedSpeed.load();
}

- (double)rawSpeed {
    return [self doubleProperty:"speed" fallback:_cachedSpeed.load()];
}

static void nuvioMpvWakeup(void *ctx) {
    MpvWebPlayer *player = (__bridge MpvWebPlayer *)ctx;
    [player scheduleMpvEventDrain];
}

- (void)startMpvEventDrain {
    mpv_handle *mpv = _mpv;
    if (!mpv) return;
    _mpvDrainStopped.store(false);
    mpv_observe_property(mpv, 2, "current-ao", MPV_FORMAT_STRING);
    mpv_observe_property(mpv, 3, kStartConfiguredProperty, MPV_FORMAT_NONE);
    mpv_set_wakeup_callback(mpv, nuvioMpvWakeup, (__bridge void *)self);
}

- (void)scheduleMpvEventDrain {
    if (_mpvDrainStopped.load()) return;
    dispatch_queue_t queue = _mpvDrainQueue;
    if (!queue) return;
    dispatch_async(queue, ^{
        [self drainMpvEvents];
    });
}

- (void)drainMpvEvents {
    if (_mpvDrainStopped.load()) return;
    mpv_handle *mpv = _mpv;
    if (!mpv) return;
    for (;;) {
        mpv_event *event = mpv_wait_event(mpv, 0);
        if (!event || event->event_id == MPV_EVENT_NONE) break;
        switch (event->event_id) {
            case MPV_EVENT_PROPERTY_CHANGE: {
                mpv_event_property *prop = (mpv_event_property *)event->data;
                if (event->reply_userdata == 3 && _startHeld.load() && !_startConfigured.load()) {
                    // The app may have finished the start's setup: tell the page now, not at the next tick.
                    __weak MpvWebPlayer *weakSelf = self;
                    dispatch_async(dispatch_get_main_queue(), ^{
                        [weakSelf syncControls];
                    });
                }
                if (event->reply_userdata == 2 && prop && prop->format == MPV_FORMAT_STRING) {
                    const char *ao = prop->data ? *(const char **)prop->data : NULL;
                    BOOL isAvf = ao && strcmp(ao, "avfoundation") == 0;
                    BOOL was = _aoIsAvfoundation.exchange(isAvf);
                    if (isAvf && !was) {
                        // The AO just came up: move the requested level onto the
                        // renderer volume now, so the first user change later does
                        // not have to migrate it (which would dip audibly while the
                        // old softvol drained out of the renderer's queue).
                        [self applyVolumeSplit:_requestedVolumePercent.load()];
                    }
                }
                break;
            }
            case MPV_EVENT_PLAYBACK_RESTART: {
                // The first frame of a held start (or of a seek made while held) is on screen.
                if (_startHeld.load() && !_startFrameReady.load()) {
                    _startFrameReadyAt.store(CACurrentMediaTime());
                    _startFrameReady.store(true);
                    __weak MpvWebPlayer *weakSelf = self;
                    dispatch_async(dispatch_get_main_queue(), ^{
                        MpvWebPlayer *player = weakSelf;
                        if (player && player->_startReleaseAfterFrame) [player releaseStartHold];
                        [player syncControls];
                    });
                }
                break;
            }
            default:
                break;
        }
    }
}

- (void)stopMpvEventDrain {
    _mpvDrainStopped.store(true);
    if (_mpv) {
        mpv_set_wakeup_callback(_mpv, NULL, NULL);
    }
    if (_mpvDrainQueue) {
        dispatch_sync(_mpvDrainQueue, ^{});
    }
}

- (void)adjustVolume:(double)delta {
    if (!_mpv) return;
    double current = [self volume] * 100.0;
    [self writeVolumePercent:current + delta];
}

- (void)setVolume:(double)level {
    if (!_mpv) return;
    [self writeVolumePercent:level * 100.0];
}

/**
 * Posts the write straight to the mpv core from whatever thread asked.
 *
 * mpv_set_property_async enqueues the request and returns — unlike
 * mpv_set_property it never waits on the core — so there is nothing to move off
 * the calling thread.
 *
 * In particular this must NOT be dispatched to _mpvEventQueue. That queue is
 * serial and also carries the 500ms syncControls batch, which makes a dozen
 * *blocking* property reads (track lists, HDR params). Queueing a volume write
 * behind that batch reintroduces exactly the latency this path exists to remove,
 * and during a sustained scroll the whole gesture serialises behind it.
 */
- (void)writeVolumePercent:(double)percent {
    double next = fmax(0.0, fmin(kMaxVolumePercent, percent));
    _requestedVolumePercent.store(next);
    [self applyVolumeSplit:next];
}

/**
 * Applies a requested level to mpv.
 *
 * With avfoundation the audible path is: softvol gain -> mpv buffer ->
 * AVSampleBufferAudioRenderer's queue -> output. mpv reports that AO as
 * "device buffer: 96000 samples" plus a 96000-sample soft buffer — at 48 kHz
 * that is up to ~4 s of audio already carrying the old gain, which is how long a
 * softvol change took to become audible. The renderer's own volume applies at
 * the output instantly, and mpv exposes it as ao-volume (0..100). So the
 * 0..100% part of the level rides ao-volume and softvol stays at unity; only
 * the boost above 100% goes through softvol, where the lag is tolerable.
 *
 * With any other AO everything goes through softvol, as before.
 */
- (void)applyVolumeSplit:(double)percent {
    mpv_handle *mpv = _mpv;
    if (!mpv) return;
    if (_aoIsAvfoundation.load()) {
        double device = fmin(100.0, percent);
        double soft = fmax(100.0, percent);
        mpv_set_property_async(mpv, 0, "ao-volume", MPV_FORMAT_DOUBLE, &device);
        mpv_set_property_async(mpv, 0, "volume", MPV_FORMAT_DOUBLE, &soft);
    } else {
        mpv_set_property_async(mpv, 0, "volume", MPV_FORMAT_DOUBLE, &percent);
    }
}

- (double)volume {
    double soft = [self doubleProperty:"volume" fallback:100.0];
    double device = _aoIsAvfoundation.load() ? [self doubleProperty:"ao-volume" fallback:100.0] : 100.0;
    return fmax(0.0, fmin(kMaxVolumePercent, soft * device / 100.0)) / 100.0;
}

- (void)setResizeMode:(int)mode {
    if (!_mpv) return;
    NSString *panscan = @"0.0";
    NSString *keepAspect = @"yes";
    switch (mode) {
        case 1:
        case 2:
            panscan = @"1.0";
            break;
        case 3:
            keepAspect = @"no";
            break;
        default:
            break;
    }

    dispatch_queue_t queue = _mpvEventQueue;
    if (!queue) {
        [self setStringProperty:"keepaspect" value:keepAspect];
        [self setStringProperty:"panscan" value:panscan];
        [self setStringProperty:"video-unscaled" value:@"no"];
        return;
    }

    dispatch_async(queue, ^{
        mpv_handle *mpv = self->_mpv;
        if (!mpv) {
            return;
        }
        mpv_set_property_string(mpv, "keepaspect", keepAspect.UTF8String);
        mpv_set_property_string(mpv, "panscan", panscan.UTF8String);
        mpv_set_property_string(mpv, "video-unscaled", "no");
    });
}

- (long long)durationMs {
    return (long long)llround(fmax(_cachedDurationSeconds.load(), 0.0) * 1000.0);
}

- (long long)positionMs {
    return (long long)llround(fmax([self estimatedPositionSeconds], 0.0) * 1000.0);
}

- (void)storeCachedPosition:(double)seconds at:(double)stamp {
    std::lock_guard<std::mutex> guard(_cachedPositionLock);
    _cachedPositionSeconds.store(std::isfinite(seconds) ? fmax(seconds, 0.0) : 0.0);
    _cachedPositionStamp = stamp;
    _cachedPositionGeneration += 1;
}

- (uint64_t)cachedPositionGeneration {
    std::lock_guard<std::mutex> guard(_cachedPositionLock);
    return _cachedPositionGeneration;
}

- (double)estimatedPositionSeconds {
    double position = 0.0;
    double stamp = 0.0;
    {
        std::lock_guard<std::mutex> guard(_cachedPositionLock);
        position = _cachedPositionSeconds.load();
        stamp = _cachedPositionStamp;
    }
    // A held start reports as playing but mpv waits on its first frame: nothing to extrapolate.
    if (!_startHeld.load() && !_cachedPaused.load() && !_cachedLoading.load() && !_cachedEnded.load()) {
        position += fmin(fmax(CACurrentMediaTime() - stamp, 0.0), 1.0) * _cachedSpeed.load();
    }
    double duration = _cachedDurationSeconds.load();
    return duration > 0.0 ? fmin(position, duration) : position;
}

- (double)rawPositionSeconds {
    double position = [self doubleProperty:"time-pos" fallback:0.0];
    return std::isfinite(position) ? fmax(position, 0.0) : 0.0;
}

- (double)effectiveCachePositionSeconds {
    double position = [self rawPositionSeconds];
    if (_initialStartSeconds > 0.0 && position + 5.0 < _initialStartSeconds) {
        return _initialStartSeconds;
    }
    return position;
}

- (double)cacheAheadSeconds {
    return [self cacheAheadSecondsForPosition:[self rawPositionSeconds]];
}

- (double)cacheAheadSecondsForPosition:(double)position {
    double safePosition = std::isfinite(position) ? fmax(position, 0.0) : 0.0;
    double effectivePosition = safePosition;
    if (_initialStartSeconds > 0.0 && safePosition + 5.0 < _initialStartSeconds) {
        effectivePosition = _initialStartSeconds;
    }
    double cacheTime = [self doubleProperty:"demuxer-cache-time" fallback:0.0];
    if (std::isfinite(cacheTime) && cacheTime > 0.0) {
        if (cacheTime >= effectivePosition - 5.0) {
            return fmax(cacheTime - effectivePosition, 0.0);
        }
        return fmax(cacheTime - safePosition, 0.0);
    }

    double cacheDuration = [self doubleProperty:"demuxer-cache-duration" fallback:0.0];
    if (std::isfinite(cacheDuration) && cacheDuration > 0.0) {
        return cacheDuration;
    }

    return 0.0;
}

- (long long)bufferedPositionMs {
    double bufferedPosition = _cachedPositionSeconds.load() + _cachedCacheAheadSeconds.load();
    return (long long)llround(fmax(bufferedPosition, 0.0) * 1000.0);
}

- (BOOL)isLoading {
    return _cachedLoading.load();
}

- (BOOL)rawLoadingWithPaused:(BOOL)paused ended:(BOOL)eofReached duration:(double)duration {
    BOOL idle = [self flagProperty:"core-idle" fallback:YES];
    BOOL bufferingCache = [self flagProperty:"paused-for-cache" fallback:NO];
    BOOL fileReady = duration > 0.0
        || [self int64Property:"track-list/count" fallback:0] > 0;
    // Held: mpv's pause is not a stall, and the start is ready only once its first frame is up.
    if (_startHeld.load()) return !fileReady || !_startFrameReady.load() || bufferingCache;
    return !fileReady || (idle && !paused && !eofReached) || bufferingCache;
}

- (BOOL)isEnded {
    return _cachedEnded.load();
}

- (BOOL)rawIsEnded {
    return [self flagProperty:"eof-reached" fallback:_cachedEnded.load()];
}

- (void)updateCachedDuration:(double)duration
                    position:(double)position
              positionReadAt:(double)positionReadAt
          positionGeneration:(uint64_t)positionGeneration
                  cacheAhead:(double)cacheAhead
                      paused:(BOOL)paused
                     loading:(BOOL)loading
                       ended:(BOOL)ended
                       speed:(double)speed {
    _cachedDurationSeconds.store(std::isfinite(duration) ? fmax(duration, 0.0) : 0.0);
    _cachedCacheAheadSeconds.store(std::isfinite(cacheAhead) ? fmax(cacheAhead, 0.0) : 0.0);
    if (_cachedLoading.load() != loading)    _cachedLoading.store(loading);
    _cachedEnded.store(ended);
    std::lock_guard<std::mutex> guard(_cachedPositionLock);
    if (_cachedPositionGeneration != positionGeneration) return;
    _cachedPositionSeconds.store(std::isfinite(position) ? fmax(position, 0.0) : 0.0);
    _cachedPositionStamp = positionReadAt;
    _cachedSpeed.store(std::isfinite(speed) ? fmax(0.25, fmin(4.0, speed)) : 1.0);
    _cachedPaused.store(paused);
}

- (NSString *)audioTracksJson {
    return [self tracksJsonForType:@"audio"];
}

- (NSString *)subtitleTracksJson {
    return [self tracksJsonForType:@"sub"];
}

- (void)selectAudioTrackId:(int)trackId {
    if (!_mpv) return;
    int64_t id = trackId;
    mpv_set_property(_mpv, "aid", MPV_FORMAT_INT64, &id);
}

- (void)setAudioLanguages:(NSString *)languages {
    if (!_mpv) return;
    mpv_set_property_string(_mpv, "alang", languages.UTF8String);
    mpv_set_property_string(_mpv, "aid", "auto");
}

- (void)selectSubtitleTrackId:(int)trackId {
    if (!_mpv) return;
    if (trackId < 0) {
        [self setStringProperty:"sid" value:@"no"];
        return;
    }
    int64_t id = trackId;
    mpv_set_property(_mpv, "sid", MPV_FORMAT_INT64, &id);
}

- (void)addSubtitleUrl:(NSString *)url {
    if (!_mpv || url.length == 0) return;
    [self command:@[@"sub-add", url, @"select"]];
}

- (void)removeExternalSubtitles {
    if (!_mpv) return;
    [self removeExternalSubtitleTracks];
    [self setStringProperty:"sid" value:@"no"];
}

- (void)removeExternalSubtitlesAndSelect:(int)trackId {
    if (!_mpv) return;
    [self removeExternalSubtitleTracks];
    if (trackId >= 0) {
        [self selectSubtitleTrackId:trackId];
    } else {
        [self setStringProperty:"sid" value:@"no"];
    }
}

- (void)setSubtitleVisible:(BOOL)visible {
    if (!_mpv) return;
    [self setStringProperty:"sub-visibility" value:visible ? @"yes" : @"no"];
}

- (void)setSubtitleDelayMs:(int)delayMs {
    if (!_mpv) return;
    int clamped = MAX(-60000, MIN(60000, delayMs));
    double delaySeconds = (double)clamped / 1000.0;
    mpv_set_property(_mpv, "sub-delay", MPV_FORMAT_DOUBLE, &delaySeconds);
}

- (void)applySubtitleAppearanceWithFont:(NSString *)font
                              fontsDir:(NSString *)fontsDir
                           shadowColor:(NSString *)shadowColor
                          shadowOffset:(double)shadowOffset
                            shadowBlur:(double)shadowBlur {
    if (!_mpv) return;
    if (fontsDir.length > 0) [self setStringProperty:"sub-fonts-dir" value:fontsDir];
    [self setStringProperty:"sub-font" value:font];
    [self setStringProperty:"sub-shadow-color" value:shadowColor];
    mpv_set_property(_mpv, "sub-shadow-offset", MPV_FORMAT_DOUBLE, &shadowOffset);
    mpv_set_property(_mpv, "sub-blur", MPV_FORMAT_DOUBLE, &shadowBlur);
}

- (void)applySubtitleStyleWithTextColor:(NSString *)textColor
                        backgroundColor:(NSString *)backgroundColor
                            outlineColor:(NSString *)outlineColor
                             outlineSize:(double)outlineSize
                                    bold:(BOOL)bold
                                fontSize:(double)fontSize
                                  subPos:(int)subPos
                               useLibass:(BOOL)useLibass
                                stripSdh:(BOOL)stripSdh {
    if (!_mpv) return;
    double size = MAX(18.0, MIN(96.0, fontSize));
    double scale = 1.0;
    int64_t position = MAX(0, MIN(150, subPos));
    double outline = MAX(0.0, MIN(8.0, outlineSize));
    NSString *resolvedTextColor = textColor ?: @"#FFFFFFFF";
    NSString *resolvedBackgroundColor = backgroundColor ?: @"#00000000";
    NSString *resolvedOutlineColor = outlineColor ?: @"#FF000000";

    BOOL modeChanged = !_hasAppliedSubtitleStyle || _appliedSubtitleUseLibass != useLibass;
    BOOL sizeChanged = !_hasAppliedSubtitleStyle || _appliedSubtitleFontSize != size;
    BOOL positionChanged = !_hasAppliedSubtitleStyle || _appliedSubtitlePosition != position;
    BOOL boldChanged = !_hasAppliedSubtitleStyle || _appliedSubtitleBold != bold;
    BOOL textColorChanged = !_hasAppliedSubtitleStyle || ![_appliedSubtitleTextColor isEqualToString:resolvedTextColor];
    BOOL backgroundColorChanged =
        !_hasAppliedSubtitleStyle || ![_appliedSubtitleBackgroundColor isEqualToString:resolvedBackgroundColor];
    BOOL outlineColorChanged =
        !_hasAppliedSubtitleStyle || ![_appliedSubtitleOutlineColor isEqualToString:resolvedOutlineColor];
    BOOL outlineSizeChanged = !_hasAppliedSubtitleStyle || _appliedSubtitleOutlineSize != outline;
    BOOL stripSdhChanged = !_hasAppliedSubtitleStyle || _appliedSubtitleStripSdh != stripSdh;

    if (modeChanged) {
        [self setStringProperty:"sub-ass-override" value:@"no"];
    }
    if (modeChanged) {
        const char *styleOverridesCommand[] = {"change-list", "sub-ass-style-overrides", "clr", "", NULL};
        mpv_command(_mpv, styleOverridesCommand);
    }
    if (modeChanged || sizeChanged) {
        mpv_set_property(_mpv, "sub-scale", MPV_FORMAT_DOUBLE, &scale);
        mpv_set_property(_mpv, "sub-font-size", MPV_FORMAT_DOUBLE, &size);
    }
    if (modeChanged || positionChanged) {
        mpv_set_property(_mpv, "sub-pos", MPV_FORMAT_INT64, &position);
    }

    {
        if (modeChanged || textColorChanged) {
            [self setStringProperty:"sub-color" value:resolvedTextColor];
        }
        if (modeChanged || backgroundColorChanged) {
            [self setStringProperty:"sub-back-color" value:resolvedBackgroundColor];
            [self setStringProperty:"sub-border-style"
                              value:[resolvedBackgroundColor hasPrefix:@"#00"] ? @"outline-and-shadow" : @"background-box"];
        }
        if (modeChanged || outlineColorChanged) {
            [self setStringProperty:"sub-outline-color" value:resolvedOutlineColor];
        }
        if (modeChanged || boldChanged) {
            [self setStringProperty:"sub-bold" value:bold ? @"yes" : @"no"];
        }
        if (modeChanged || outlineSizeChanged) {
            mpv_set_property(_mpv, "sub-outline-size", MPV_FORMAT_DOUBLE, &outline);
        }
    }
    if (stripSdhChanged) {
        [self setStringProperty:"sub-filter-sdh" value:stripSdh ? @"yes" : @"no"];
        [self setStringProperty:"sub-filter-sdh-harder" value:stripSdh ? @"yes" : @"no"];
    }

    _hasAppliedSubtitleStyle = YES;
    _appliedSubtitleUseLibass = useLibass;
    _appliedSubtitleTextColor = resolvedTextColor;
    _appliedSubtitleBackgroundColor = resolvedBackgroundColor;
    _appliedSubtitleOutlineColor = resolvedOutlineColor;
    _appliedSubtitleOutlineSize = outline;
    _appliedSubtitleBold = bold;
    _appliedSubtitleFontSize = size;
    _appliedSubtitlePosition = position;
    _appliedSubtitleStripSdh = stripSdh;
}

- (double)doubleProperty:(const char *)name fallback:(double)fallback {
    if (!_mpv) return fallback;
    double value = fallback;
    if (mpv_get_property(_mpv, name, MPV_FORMAT_DOUBLE, &value) < 0) {
        return fallback;
    }
    return value;
}

- (long long)int64Property:(const char *)name fallback:(long long)fallback {
    if (!_mpv) return fallback;
    int64_t value = fallback;
    if (mpv_get_property(_mpv, name, MPV_FORMAT_INT64, &value) < 0) {
        return fallback;
    }
    return value;
}

- (BOOL)flagProperty:(const char *)name fallback:(BOOL)fallback {
    if (!_mpv) return fallback;
    int flag = fallback ? 1 : 0;
    if (mpv_get_property(_mpv, name, MPV_FORMAT_FLAG, &flag) < 0) {
        return fallback;
    }
    return flag != 0;
}

- (mpv_handle *)qualityHandle { return _mpv; }

static id qualityNodeObject(const mpv_node &node) {
    switch (node.format) {
        case MPV_FORMAT_STRING: return node.u.string ? [NSString stringWithUTF8String:node.u.string] : @"";
        case MPV_FORMAT_FLAG: return @(node.u.flag != 0);
        case MPV_FORMAT_INT64: return @(node.u.int64);
        case MPV_FORMAT_DOUBLE: return @(node.u.double_);
        case MPV_FORMAT_NODE_ARRAY: {
            NSMutableArray *items = [NSMutableArray array];
            for (int i=0; node.u.list && i<node.u.list->num; i++) [items addObject:qualityNodeObject(node.u.list->values[i]) ?: NSNull.null];
            return items;
        }
        case MPV_FORMAT_NODE_MAP: {
            NSMutableDictionary *items = [NSMutableDictionary dictionary];
            for (int i=0; node.u.list && i<node.u.list->num; i++) {
                NSString *key = [NSString stringWithUTF8String:node.u.list->keys[i]];
                items[key] = qualityNodeObject(node.u.list->values[i]) ?: NSNull.null;
            }
            return items;
        }
        default: return NSNull.null;
    }
}

- (NSString *)stringProperty:(const char *)name fallback:(NSString *)fallback {
    if (!_mpv) return fallback ?: @"";
    if (strcmp(name, "track-list") == 0) {
        mpv_node node{};
        if (mpv_get_property(_mpv, name, MPV_FORMAT_NODE, &node) < 0) return @"[]";
        id object = qualityNodeObject(node);
        mpv_free_node_contents(&node);
        NSData *data = [NSJSONSerialization dataWithJSONObject:object options:NSJSONWritingFragmentsAllowed error:nil];
        return data ? [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding] : @"[]";
    }
    char *value = nullptr;
    if (mpv_get_property(_mpv, name, MPV_FORMAT_STRING, &value) < 0 || !value) {
        return fallback ?: @"";
    }
    NSString *result = [NSString stringWithUTF8String:value] ?: (fallback ?: @"");
    mpv_free(value);
    return result;
}

- (void)setStringProperty:(const char *)name value:(NSString *)value {
    if (!_mpv) return;
    mpv_set_property_string(_mpv, name, (value ?: @"").UTF8String);
}

- (void)command:(NSArray<NSString *> *)args {
    if (!_mpv || args.count == 0) return;
    std::vector<const char *> cargs;
    cargs.reserve(args.count + 1);
    for (NSString *arg in args) {
        cargs.push_back((arg ?: @"").UTF8String);
    }
    cargs.push_back(nullptr);
    mpv_command(_mpv, cargs.data());
}

- (void)removeExternalSubtitleTracks {
    long long count = [self int64Property:"track-list/count" fallback:0];
    if (count <= 0) return;
    for (long long index = count - 1; index >= 0; index--) {
        NSString *typeKey = [NSString stringWithFormat:@"track-list/%lld/type", index];
        NSString *externalKey = [NSString stringWithFormat:@"track-list/%lld/external", index];
        NSString *idKey = [NSString stringWithFormat:@"track-list/%lld/id", index];
        NSString *type = [self stringProperty:typeKey.UTF8String fallback:@""];
        BOOL external = [self flagProperty:externalKey.UTF8String fallback:NO];
        if ([type isEqualToString:@"sub"] && external) {
            long long trackId = [self int64Property:idKey.UTF8String fallback:-1];
            if (trackId >= 0) {
                [self command:@[@"sub-remove", [NSString stringWithFormat:@"%lld", trackId]]];
            }
        }
    }
}

- (NSString *)tracksJsonForType:(NSString *)wantedType {
    if (!_mpv) return @"[]";
    NSMutableArray<NSDictionary *> *tracks = [NSMutableArray array];
    NSData *snapshotData = [[self stringProperty:"track-list" fallback:@"[]"] dataUsingEncoding:NSUTF8StringEncoding];
    id snapshot = snapshotData ? [NSJSONSerialization JSONObjectWithData:snapshotData options:0 error:nil] : nil;
    if (![snapshot isKindOfClass:NSArray.class]) return @"[]";
    int logicalIndex = 0;
    for (NSDictionary *item in snapshot) {
        if (![item isKindOfClass:NSDictionary.class]) continue;
        NSString *(^text)(NSString *) = ^NSString *(NSString *key) {
            id value = item[key];
            return [value isKindOfClass:NSString.class] ? [value stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet] : @"";
        };
        NSString *type = text(@"type");
        if (![type isEqualToString:wantedType]) continue;
        long long trackId = [item[@"id"] longLongValue];
        NSString *title = text(@"title"), *language = text(@"lang"), *codec = text(@"codec");
        NSString *decoderDescription = text(@"decoder-desc"), *channels = text(@"demux-channels");
        long long channelCount = [item[@"demux-channel-count"] longLongValue];
        BOOL selected = [item[@"selected"] boolValue], forced = [item[@"forced"] boolValue];
        NSString *label = [self formatTrackTitleWithType:type
                                                   index:logicalIndex
                                                   title:title
                                                language:language
                                                   codec:codec
                                      decoderDescription:decoderDescription
                                                channels:channels
                                            channelCount:(int)channelCount];
        [tracks addObject:@{
            @"index": @(logicalIndex),
            @"id": [NSString stringWithFormat:@"%lld", trackId],
            @"label": label ?: @"",
            @"language": language ?: @"",
            @"selected": @(selected),
            @"forced": @(forced),
            @"external": @([item[@"external"] boolValue]),
        }];
        logicalIndex += 1;
    }

    NSData *data = [NSJSONSerialization dataWithJSONObject:tracks options:0 error:nil];
    if (!data) return @"[]";
    return [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding] ?: @"[]";
}

- (NSString *)trackStringAtIndex:(long long)index field:(NSString *)field {
    NSString *key = [NSString stringWithFormat:@"track-list/%lld/%@", index, field];
    return [[self stringProperty:key.UTF8String fallback:@""] stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet];
}

- (NSString *)formatTrackTitleWithType:(NSString *)type
                                 index:(int)index
                                 title:(NSString *)title
                              language:(NSString *)language
                                 codec:(NSString *)codec
                    decoderDescription:(NSString *)decoderDescription
                              channels:(NSString *)channels
                          channelCount:(int)channelCount {
    NSString *base = [self ifNotBlank:title]
        ?: [self localizedLanguageName:language]
        ?: ([type isEqualToString:@"sub"]
            ? [NSString stringWithFormat:@"Subtitle %d", index + 1]
            : [NSString stringWithFormat:@"Track %d", index + 1]);
    NSString *codecName = [self codecDisplayName:codec] ?: [self codecDisplayName:decoderDescription];
    NSString *channelName = [type isEqualToString:@"audio"]
        ? [self channelLayoutNameWithChannels:channels channelCount:channelCount]
        : nil;
    NSMutableArray<NSString *> *details = [NSMutableArray array];
    for (NSString *detail in @[channelName ?: @"", codecName ?: @""]) {
        if (detail.length == 0) continue;
        if ([base rangeOfString:detail options:NSCaseInsensitiveSearch].location == NSNotFound) {
            [details addObject:detail];
        }
    }
    return details.count == 0
        ? base
        : [NSString stringWithFormat:@"%@ (%@)", base, [details componentsJoinedByString:@", "]];
}

- (NSString *)ifNotBlank:(NSString *)value {
    NSString *trimmed = [(value ?: @"") stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet];
    return trimmed.length == 0 ? nil : trimmed;
}

- (NSString *)localizedLanguageName:(NSString *)languageCode {
    NSString *code = [self ifNotBlank:languageCode];
    if (!code) return nil;
    return [[NSLocale currentLocale] displayNameForKey:NSLocaleLanguageCode value:code] ?: code;
}

- (NSString *)channelLayoutNameWithChannels:(NSString *)channels channelCount:(int)channelCount {
    NSString *normalized = [self ifNotBlank:channels];
    if (normalized && ![normalized.lowercaseString hasPrefix:@"unknown"]) {
        NSString *lower = normalized.lowercaseString;
        if ([lower isEqualToString:@"mono"]) return @"Mono";
        if ([lower isEqualToString:@"stereo"]) return @"Stereo";
        return normalized;
    }
    switch (channelCount) {
        case 1: return @"Mono";
        case 2: return @"Stereo";
        case 6: return @"5.1";
        case 8: return @"7.1";
        default:
            return channelCount > 0 ? [NSString stringWithFormat:@"%dch", channelCount] : nil;
    }
}

- (NSString *)codecDisplayName:(NSString *)value {
    NSString *raw = [self ifNotBlank:value];
    if (!raw) return nil;
    NSString *codec = raw.lowercaseString;
    if ([codec containsString:@"eac3"] || [codec containsString:@"e-ac-3"] || [codec containsString:@"e ac-3"]) {
        return ([codec containsString:@"joc"] || [codec containsString:@"atmos"]) ? @"E-AC-3-JOC" : @"E-AC-3";
    }
    if ([codec containsString:@"truehd"] || [codec containsString:@"true hd"]) return @"TrueHD";
    if ([codec containsString:@"ac3"] || [codec containsString:@"ac-3"]) return @"AC-3";
    if ([codec containsString:@"dts-hd"] || [codec containsString:@"dtshd"] || [codec containsString:@"dts hd"]) return @"DTS-HD";
    if ([codec containsString:@"dts"] || [codec isEqualToString:@"dca"]) return @"DTS";
    if ([codec containsString:@"aac"]) return @"AAC";
    if ([codec containsString:@"mp3"] || [codec containsString:@"mpeg audio"]) return @"MP3";
    if ([codec containsString:@"mp2"]) return @"MP2";
    if ([codec containsString:@"opus"]) return @"Opus";
    if ([codec containsString:@"vorbis"]) return @"Vorbis";
    if ([codec containsString:@"flac"]) return @"FLAC";
    if ([codec containsString:@"alac"]) return @"ALAC";
    if ([codec containsString:@"pcm"] || [codec containsString:@"wav"]) return @"WAV";
    if ([codec containsString:@"amr_wb"] || [codec containsString:@"amr-wb"]) return @"AMR-WB";
    if ([codec containsString:@"amr_nb"] || [codec containsString:@"amr-nb"]) return @"AMR-NB";
    if ([codec containsString:@"amr"]) return @"AMR";
    if ([codec containsString:@"iamf"]) return @"IAMF";
    if ([codec containsString:@"mpegh"] || [codec containsString:@"mpeg-h"]) return @"MPEG-H";
    if ([codec containsString:@"pgs"] || [codec containsString:@"hdmv"]) return @"PGS";
    if ([codec containsString:@"subrip"] || [codec isEqualToString:@"srt"]) return @"SRT";
    if ([codec containsString:@"ass"] || [codec containsString:@"ssa"]) return @"SSA";
    if ([codec containsString:@"webvtt"] || [codec isEqualToString:@"vtt"]) return @"VTT";
    if ([codec containsString:@"ttml"]) return @"TTML";
    if ([codec containsString:@"mov_text"] || [codec containsString:@"tx3g"]) return @"TX3G";
    if ([codec containsString:@"dvb"]) return @"DVB";
    return raw;
}

- (void)handleScriptMessage:(NSDictionary *)message {
    NSString *type = message[@"type"];
    if (![type isKindOfClass:[NSString class]]) {
        return;
    }

    id rawValue = message[@"value"];
    NSNumber *value = [rawValue isKindOfClass:[NSNumber class]] ? rawValue : nil;
    if ([type isEqualToString:@"firstPaint"]) {
        [self revealAfterFirstPaintAnimated:YES];
        return;
    }
    if ([type isEqualToString:@"startPlayback"]) {
        [self releaseStartHold];
        return;
    }
    if ([type isEqualToString:@"controlsReady"]) {
        _controlsWebReady = YES;
        [self flushPendingControlsJsonIfReady];
        [self syncControls];
        return;
    }
    if ([type isEqualToString:@"selectSubtitleTrack"] && value) {
        [self selectSubtitleTrackId:(int)llround(value.doubleValue)];
        [self syncControls];
        return;
    }
    if ([type isEqualToString:@"setPlaybackState"] || [type isEqualToString:@"setPlaybackStateQuiet"]) {
        BOOL shouldPlay = value && value.doubleValue >= 0.5;
        if (shouldPlay && [self isEnded]) {
            [self seekToMilliseconds:0];
        }
        [self setPaused:!shouldPlay];
        if (_eventSink && _eventMethod) {
            [self sendPlayerEvent:type value:shouldPlay ? 1.0 : 0.0];
        }
        return;
    }
    if ([type isEqualToString:@"toggleFullscreen"]) {
        [self beginFullscreenTransitionWithReason:@"control-toggle"];
    }
    if ([type isEqualToString:@"dragWindow"]) {
        if (_embeddedContainer) return;
        [self beginWindowTrackingWithEdge:0];
        return;
    }
    if ([type isEqualToString:@"resizeWindow"] && value) {
        if (_embeddedContainer) return;
        NSInteger edge = (NSInteger)llround(value.doubleValue);
        if (edge >= 10 && edge <= 17) {
            [self beginWindowTrackingWithEdge:edge];
        }
        return;
    }

    if (_eventSink && _eventMethod) {
        [self sendPlayerEvent:type value:value ? value.doubleValue : 0.0];
        return;
    }

    if ([type isEqualToString:@"toggle"]) {
        [self setPaused:![self isPaused]];
        [self syncControls];
    } else if ([type isEqualToString:@"seekPercent"]) {
        double duration = [self doubleProperty:"duration" fallback:0.0];
        if (duration > 0.0 && value) {
            [self seekToMilliseconds:(long long)llround(duration * value.doubleValue * 1000.0)];
        }
    } else if ([type isEqualToString:@"scrubFinish"] && value) {
        [self seekToMilliseconds:(long long)llround(value.doubleValue)];
    }
}

- (NSEvent *)handleMediaKeyEvent:(NSEvent *)event {
    if (event.type != NSEventTypeSystemDefined || event.subtype != NX_SUBTYPE_AUX_CONTROL_BUTTONS) {
        return event;
    }

    NSInteger data = event.data1;
    int keyCode = (int)((data & 0xFFFF0000) >> 16);
    NSString *eventType = nil;
    switch (keyCode) {
        case NX_KEYTYPE_PLAY:
            eventType = @"keyboardToggle";
            break;
        case NX_KEYTYPE_NEXT:
        case NX_KEYTYPE_FAST:
            eventType = @"keyboardSeekForward";
            break;
        case NX_KEYTYPE_PREVIOUS:
        case NX_KEYTYPE_REWIND:
            eventType = @"keyboardSeekBack";
            break;
        default:
            break;
    }
    if (!eventType) {
        return event;
    }

    NSWindow *hostWindow = _hostView.window;
    if (!NSApp.isActive || (hostWindow && NSApp.keyWindow && NSApp.keyWindow != hostWindow)) {
        return event;
    }

    int keyFlags = (int)(data & 0x0000FFFF);
    int keyState = (keyFlags & 0x0000FF00) >> 8;
    BOOL isKeyDown = keyState == 0x0A;
    BOOL isRepeat = (keyFlags & 0x1) != 0;
    if (isKeyDown && !isRepeat && !_remoteCommandsActive) {
        [self dispatchMediaKeyPlayerEvent:eventType];
    }
    return nil;
}

// Registers with the system's now-playing infrastructure so macOS (rcd) routes
// hardware media keys here instead of launching the default media app (Music).
// While registration is active, the local NSSystemDefined monitor only swallows
// the raw key events; playback commands arrive through these handlers.
- (void)activateRemoteCommands {
    if (_isStaging) return;
    if (_remoteCommandsActive) {
        return;
    }
    _remoteCommandsActive = YES;
    __weak MpvWebPlayer *weakSelf = self;
    MPRemoteCommandCenter *center = [MPRemoteCommandCenter sharedCommandCenter];
    [center.togglePlayPauseCommand addTargetWithHandler:^MPRemoteCommandHandlerStatus(MPRemoteCommandEvent *event) {
        [weakSelf dispatchMediaKeyPlayerEvent:@"keyboardToggle"];
        return MPRemoteCommandHandlerStatusSuccess;
    }];
    [center.playCommand addTargetWithHandler:^MPRemoteCommandHandlerStatus(MPRemoteCommandEvent *event) {
        MpvWebPlayer *strongSelf = weakSelf;
        if (strongSelf && strongSelf->_cachedPaused.load()) {
            [strongSelf dispatchMediaKeyPlayerEvent:@"keyboardToggle"];
        }
        return MPRemoteCommandHandlerStatusSuccess;
    }];
    [center.pauseCommand addTargetWithHandler:^MPRemoteCommandHandlerStatus(MPRemoteCommandEvent *event) {
        MpvWebPlayer *strongSelf = weakSelf;
        if (strongSelf && !strongSelf->_cachedPaused.load()) {
            [strongSelf dispatchMediaKeyPlayerEvent:@"keyboardToggle"];
        }
        return MPRemoteCommandHandlerStatusSuccess;
    }];
    [center.nextTrackCommand addTargetWithHandler:^MPRemoteCommandHandlerStatus(MPRemoteCommandEvent *event) {
        [weakSelf dispatchMediaKeyPlayerEvent:@"keyboardSeekForward"];
        return MPRemoteCommandHandlerStatusSuccess;
    }];
    [center.previousTrackCommand addTargetWithHandler:^MPRemoteCommandHandlerStatus(MPRemoteCommandEvent *event) {
        [weakSelf dispatchMediaKeyPlayerEvent:@"keyboardSeekBack"];
        return MPRemoteCommandHandlerStatusSuccess;
    }];
    MPNowPlayingInfoCenter *info = [MPNowPlayingInfoCenter defaultCenter];
    info.playbackState = MPNowPlayingPlaybackStatePlaying;
}

- (void)deactivateRemoteCommands {
    if (!_remoteCommandsActive) {
        return;
    }
    _remoteCommandsActive = NO;
    MPRemoteCommandCenter *center = [MPRemoteCommandCenter sharedCommandCenter];
    [center.togglePlayPauseCommand removeTarget:nil];
    [center.playCommand removeTarget:nil];
    [center.pauseCommand removeTarget:nil];
    [center.nextTrackCommand removeTarget:nil];
    [center.previousTrackCommand removeTarget:nil];
    MPNowPlayingInfoCenter *info = [MPNowPlayingInfoCenter defaultCenter];
    info.playbackState = MPNowPlayingPlaybackStateStopped;
    info.nowPlayingInfo = nil;
    _lastNowPlayingTitle = nil;
    [_nowPlayingArtworkTask cancel];
    _nowPlayingArtworkTask = nil;
    _nowPlayingArtwork = nil;
    _nowPlayingArtworkUrl = nil;
    _nowPlayingTitleOverride = nil;
    _nowPlayingSubtitle = nil;
}

- (void)setNowPlayingArtworkUrlString:(NSString *)urlString {
    NSString *cleaned = urlString ?: @"";
    if ([cleaned isEqualToString:_nowPlayingArtworkUrl ?: @""]) {
        return;
    }
    _nowPlayingArtworkUrl = cleaned;
    [_nowPlayingArtworkTask cancel];
    _nowPlayingArtworkTask = nil;
    _nowPlayingArtwork = nil;
    NSURL *url = (cleaned.length > 0) ? [NSURL URLWithString:cleaned] : nil;
    if (!url) {
        [self pushNowPlayingArtwork];
        return;
    }
    __weak MpvWebPlayer *weakSelf = self;
    _nowPlayingArtworkTask = [[NSURLSession sharedSession] dataTaskWithURL:url
                                                         completionHandler:^(NSData *data, NSURLResponse *response, NSError *error) {
        if (error || !data) {
            return;
        }
        NSImage *image = [[NSImage alloc] initWithData:data];
        if (!image) {
            return;
        }
        MPMediaItemArtwork *artwork = [[MPMediaItemArtwork alloc] initWithBoundsSize:image.size
                                                                      requestHandler:^NSImage *(CGSize size) {
            return image;
        }];
        dispatch_async(dispatch_get_main_queue(), ^{
            MpvWebPlayer *strongSelf = weakSelf;
            if (!strongSelf || ![cleaned isEqualToString:strongSelf->_nowPlayingArtworkUrl ?: @""]) {
                return;
            }
            strongSelf->_nowPlayingArtwork = artwork;
            strongSelf->_nowPlayingArtworkTask = nil;
            [strongSelf pushNowPlayingArtwork];
        });
    }];
    [_nowPlayingArtworkTask resume];
}

// Title/subtitle come from the app's own metadata (show name, "S1E4 - Episode")
// rather than mpv's media-title, which for streams is just the file name.
- (void)setNowPlayingTitle:(NSString *)title subtitle:(NSString *)subtitle artworkUrl:(NSString *)artworkUrl {
    NSString *cleanTitle = title ?: @"";
    NSString *cleanSubtitle = subtitle ?: @"";
    if (![cleanTitle isEqualToString:_nowPlayingTitleOverride ?: @""]
        || ![cleanSubtitle isEqualToString:_nowPlayingSubtitle ?: @""]) {
        _nowPlayingTitleOverride = cleanTitle;
        _nowPlayingSubtitle = cleanSubtitle;
        _nowPlayingMetadataDirty = YES;
    }
    [self setNowPlayingArtworkUrlString:artworkUrl];
}

// Merges the artwork into whatever now-playing info is currently published,
// without waiting for the next periodic update.
- (void)pushNowPlayingArtwork {
    if (!_remoteCommandsActive) {
        return;
    }
    MPNowPlayingInfoCenter *info = [MPNowPlayingInfoCenter defaultCenter];
    NSMutableDictionary *nowPlaying = [info.nowPlayingInfo mutableCopy] ?: [NSMutableDictionary dictionary];
    if (_nowPlayingArtwork) {
        nowPlaying[MPMediaItemPropertyArtwork] = _nowPlayingArtwork;
    } else {
        [nowPlaying removeObjectForKey:MPMediaItemPropertyArtwork];
    }
    info.nowPlayingInfo = nowPlaying;
}

- (void)updateNowPlayingWithTitle:(NSString *)title
                         duration:(double)duration
                         position:(double)position
                           paused:(BOOL)paused
                            speed:(double)speed {
    if (!_remoteCommandsActive) {
        return;
    }
    // The system extrapolates elapsed time from rate, so only push an update on
    // a real change (state, title, duration, speed, or a seek).
    NSTimeInterval now = NSDate.timeIntervalSinceReferenceDate;
    double expectedPosition = _lastNowPlayingPosition
        + (_lastNowPlayingPaused ? 0.0 : (now - _lastNowPlayingPushedAt) * _lastNowPlayingSpeed);
    BOOL seeked = fabs(position - expectedPosition) > 3.0;
    NSString *displayTitle = (_nowPlayingTitleOverride.length > 0) ? _nowPlayingTitleOverride : title;
    BOOL changed = _nowPlayingMetadataDirty
        || paused != _lastNowPlayingPaused
        || fabs(duration - _lastNowPlayingDuration) > 0.5
        || fabs(speed - _lastNowPlayingSpeed) > 0.01
        || seeked
        || (displayTitle && ![displayTitle isEqualToString:_lastNowPlayingTitle ?: @""]);
    if (!changed) {
        return;
    }
    _nowPlayingMetadataDirty = NO;
    _lastNowPlayingPaused = paused;
    _lastNowPlayingDuration = duration;
    _lastNowPlayingPosition = position;
    _lastNowPlayingSpeed = speed;
    _lastNowPlayingTitle = displayTitle;
    _lastNowPlayingPushedAt = now;
    NSMutableDictionary *nowPlaying = [NSMutableDictionary dictionary];
    nowPlaying[MPNowPlayingInfoPropertyMediaType] = @(MPNowPlayingInfoMediaTypeVideo);
    nowPlaying[MPMediaItemPropertyTitle] = (displayTitle.length > 0) ? displayTitle : @"Nuvio";
    if (_nowPlayingSubtitle.length > 0) {
        nowPlaying[MPMediaItemPropertyArtist] = _nowPlayingSubtitle;
    }
    if (duration > 0.0) {
        nowPlaying[MPMediaItemPropertyPlaybackDuration] = @(duration);
    }
    nowPlaying[MPNowPlayingInfoPropertyElapsedPlaybackTime] = @(position);
    nowPlaying[MPNowPlayingInfoPropertyPlaybackRate] = @(paused ? 0.0 : speed);
    if (_nowPlayingArtwork) {
        nowPlaying[MPMediaItemPropertyArtwork] = _nowPlayingArtwork;
    }
    MPNowPlayingInfoCenter *info = [MPNowPlayingInfoCenter defaultCenter];
    info.nowPlayingInfo = nowPlaying;
    info.playbackState = paused ? MPNowPlayingPlaybackStatePaused : MPNowPlayingPlaybackStatePlaying;
}

- (void)dispatchMediaKeyPlayerEvent:(NSString *)type {
    if (_eventSink && _eventMethod) {
        [self sendPlayerEvent:type value:0.0];
        return;
    }

    if ([type isEqualToString:@"keyboardToggle"]) {
        [self setPaused:![self isPaused]];
        [self syncControls];
    } else if ([type isEqualToString:@"keyboardSeekForward"]) {
        [self seekByMilliseconds:10 * 1000];
        [self syncControls];
    } else if ([type isEqualToString:@"keyboardSeekBack"]) {
        [self seekByMilliseconds:-10 * 1000];
        [self syncControls];
    }
}

@end

// A JVM thread has no autorelease pool that ever drains: what a bridge call autoreleases on it
// stays until the thread ends, and a polled call grows without limit (the second subtitle's
// half-second track list read reached 13 GB overnight, NUVIO-BUG-124). Every JNI entry point in
// this file opens one as its first statement. PlayerBridgeAutoreleasePoolTest checks that.
extern "C" void *objc_autoreleasePoolPush(void);
extern "C" void objc_autoreleasePoolPop(void *pool);
struct JniAutoreleasePool {
    void *token = objc_autoreleasePoolPush();
    ~JniAutoreleasePool() { objc_autoreleasePoolPop(token); }
    JniAutoreleasePool() = default;
    JniAutoreleasePool(const JniAutoreleasePool &) = delete;
    JniAutoreleasePool &operator=(const JniAutoreleasePool &) = delete;
};

static void runOnMainSync(dispatch_block_t block) {
    if ([NSThread isMainThread]) {
        block();
    } else {
        dispatch_sync(dispatch_get_main_queue(), block);
    }
}

static void runOnMainAsync(dispatch_block_t block) {
    if ([NSThread isMainThread]) {
        block();
    } else {
        dispatch_async(dispatch_get_main_queue(), block);
    }
}

// A player handle is an id in this registry, never the object's address. Kotlin reads with a
// handle it captured earlier (snapshot() makes a dozen calls with one) while a buffered quality
// promotion disposes that handle on the teardown thread. Casting the handle back to the object
// retained a freed player and killed the app in objc_retain (NUVIO-BUG-124's pools freed it
// promptly, NUVIO-BUG-125). Every entry point resolves its handle through PlayerCall: a disposed
// handle resolves to nil and the call returns its empty value, and dispose waits for the calls
// already inside the player before mpv is destroyed. NativeBridgeDisposeRaceLiveTest covers it.
namespace {
struct PlayerSlot {
    MpvWebPlayer *player;
    int callsInFlight = 0;
};
// Never destroyed: a static destructor at exit would release live players off the main thread,
// and a bridge call during JVM shutdown would lock a destroyed mutex.
std::mutex &gPlayersLock = *new std::mutex;
std::condition_variable &gPlayerCallsFinished = *new std::condition_variable;
auto &gPlayers = *new std::unordered_map<jlong, std::shared_ptr<PlayerSlot>>;
jlong gNextPlayerHandle = 1;
}

static jlong registerPlayer(MpvWebPlayer *player) {
    auto slot = std::make_shared<PlayerSlot>();
    slot->player = player;
    std::lock_guard<std::mutex> guard(gPlayersLock);
    jlong handle = gNextPlayerHandle++;
    gPlayers[handle] = slot;
    return handle;
}

// Holds a live player for the length of one JNI call. Declare it after the pool.
class PlayerCall {
public:
    explicit PlayerCall(jlong handle) {
        if (!handle) return;
        std::lock_guard<std::mutex> guard(gPlayersLock);
        auto found = gPlayers.find(handle);
        if (found == gPlayers.end()) return;
        slot_ = found->second;
        slot_->callsInFlight++;
        player = slot_->player;
    }
    ~PlayerCall() {
        player = nil; // dropped before the count, so a finished call never frees the player itself
        if (!slot_) return;
        std::lock_guard<std::mutex> guard(gPlayersLock);
        if (--slot_->callsInFlight == 0) gPlayerCallsFinished.notify_all();
    }
    PlayerCall(const PlayerCall &) = delete;
    PlayerCall &operator=(const PlayerCall &) = delete;
    MpvWebPlayer *player = nil;
private:
    std::shared_ptr<PlayerSlot> slot_;
};

// Removes the handle so no new call can reach the player, then waits for the calls already in it.
// Called on Kotlin's teardown threads, never on the main thread: a call in flight may itself wait
// for the main thread.
static MpvWebPlayer *unregisterPlayer(jlong handle) {
    std::unique_lock<std::mutex> lock(gPlayersLock);
    auto found = gPlayers.find(handle);
    if (found == gPlayers.end()) return nil;
    auto slot = found->second;
    gPlayers.erase(found);
    gPlayerCallsFinished.wait(lock, [&] { return slot->callsInFlight == 0; });
    MpvWebPlayer *player = slot->player;
    slot->player = nil;
    return player;
}

static void throwJavaError(JNIEnv *env, NSString *message) {
    jclass exceptionClass = env->FindClass("java/lang/IllegalStateException");
    if (exceptionClass) {
        env->ThrowNew(exceptionClass, message.UTF8String);
    }
}

// Never NewStringUTF for text from a file: it expects Java's modified UTF-8, and an emoji in a track
// or chapter name broke the whole track list (NUVIO-BUG-159, shared/jni_strings.h).
static jstring javaString(JNIEnv *env, NSString *value) {
    std::vector<jchar> characters(value.length + 1);
    [value getCharacters:(unichar *)characters.data() range:NSMakeRange(0, value.length)];
    return env->NewString(characters.data(), (jsize)value.length);
}

static std::string jstringToString(JNIEnv *env, jstring value) {
    if (!value) return std::string();
    jsize length = env->GetStringLength(value);
    const jchar *chars = env->GetStringChars(value, nullptr);
    if (!chars) {
        return std::string();
    }
    NSString *string = [NSString stringWithCharacters:(const unichar *)chars length:(NSUInteger)length];
    env->ReleaseStringChars(value, chars);

    NSData *data = [string dataUsingEncoding:NSUTF8StringEncoding];
    if (!data) {
        return std::string();
    }
    std::string result((const char *)data.bytes, data.length);
    return result;
}

static NSArray<NSString *> *jstringArrayToNSArray(JNIEnv *env, jobjectArray values) {
    NSMutableArray<NSString *> *result = [NSMutableArray array];
    if (!values) {
        return result;
    }
    jsize count = env->GetArrayLength(values);
    for (jsize index = 0; index < count; index++) {
        jstring item = (jstring)env->GetObjectArrayElement(values, index);
        std::string value = jstringToString(env, item);
        if (!value.empty()) {
            [result addObject:[NSString stringWithUTF8String:value.c_str()]];
        }
        env->DeleteLocalRef(item);
    }
    return result;
}

// The AWT event thread can spend several seconds composing Home. Let AVFoundation
// present the silent intro directly to Core Animation during that work.
@interface NuvioLaunchView : NSView
@end
@implementation NuvioLaunchView
- (CALayer *)makeBackingLayer { return [AVPlayerLayer layer]; }
- (NSView *)hitTest:(NSPoint)point {
    // Keep an opaque intro from activating Home, but never block clicks after a late JVM cleanup.
    CALayer *visible = self.layer.presentationLayer ?: self.layer;
    return visible.opacity > 0 ? [super hitTest:point] : nil;
}
@end

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_core_ui_MacLaunchIntro_attach(JNIEnv *env, jobject, jlong viewPtr, jstring path) {
    JniAutoreleasePool pool;
    NSString *file = [NSString stringWithUTF8String:jstringToString(env, path).c_str()];
    __block NuvioLaunchView *overlay = nil;
    runOnMainSync(^{
        // Resolve by identity, without dereferencing a peer that may already have closed.
        for (NSWindow *window in NSApp.windows) {
            NSView *host = window.contentView;
            if (!host || (jlong)(intptr_t)(__bridge void *)host != viewPtr) continue;
            overlay = [[NuvioLaunchView alloc] initWithFrame:host.bounds];
            overlay.autoresizingMask = NSViewWidthSizable | NSViewHeightSizable;
            overlay.wantsLayer = YES;
            AVPlayerLayer *layer = (AVPlayerLayer *)overlay.layer;
            layer.videoGravity = AVLayerVideoGravityResizeAspectFill;
            layer.backgroundColor = [NSColor colorWithSRGBRed:1/255.0 green:1/255.0 blue:5/255.0 alpha:1].CGColor;
            AVPlayer *player = [AVPlayer playerWithURL:[NSURL fileURLWithPath:file]];
            player.muted = YES;
            player.allowsExternalPlayback = NO;
            player.actionAtItemEnd = AVPlayerActionAtItemEndPause;
            // Last complete wordmark before the source fades to black (frame 200).
            player.currentItem.forwardPlaybackEndTime = CMTimeMake(201, 60);
            layer.player = player;
            [host addSubview:overlay positioned:NSWindowAbove relativeTo:nil];
            [player play];
            break;
        }
    });
    return (jlong)(intptr_t)(__bridge_retained void *)overlay;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_core_ui_MacLaunchIntro_armFadeWhenReady(
    JNIEnv *, jobject, jlong handle, jlong fadeStartMs, jlong fadeMs
) {
    JniAutoreleasePool pool;
    NuvioLaunchView *view = (__bridge NuvioLaunchView *)(void *)(intptr_t)handle;
    __block jlong position = 0;
    runOnMainSync(^{
        AVPlayerLayer *layer = (AVPlayerLayer *)view.layer;
        AVPlayer *player = layer.player;
        if (!view.window || player.status == AVPlayerStatusFailed || player.currentItem.status == AVPlayerItemStatusFailed) {
            position = -1;
        } else if (layer.readyForDisplay && CMTIME_IS_NUMERIC(player.currentTime)) {
            position = (jlong)(CMTimeGetSeconds(player.currentTime) * 1000);
            // fadeMs <= 0 only reports the first frame: the fade waits for Home in remove().
            if (position > 0 && fadeMs > 0) {
                // Commit the entire animation with the first frame. Core Animation will reveal
                // Home on time even when the JVM cannot service a timer or a recomposition.
                CABasicAnimation *fade = [CABasicAnimation animationWithKeyPath:@"opacity"];
                fade.fromValue = @1;
                fade.toValue = @0;
                fade.beginTime = [layer convertTime:CACurrentMediaTime() fromLayer:nil]
                    + MAX(0, fadeStartMs - position) / 1000.0;
                fade.duration = fadeMs / 1000.0;
                fade.timingFunction = [CAMediaTimingFunction functionWithName:kCAMediaTimingFunctionEaseInEaseOut];
                fade.fillMode = kCAFillModeForwards;
                fade.removedOnCompletion = NO;
                [layer addAnimation:fade forKey:@"launchFade"];
            }
        }
    });
    return position;
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_core_ui_MacLaunchIntro_remove(JNIEnv *, jobject, jlong handle, jlong fadeMs) {
    JniAutoreleasePool pool;
    NuvioLaunchView *view = (__bridge_transfer NuvioLaunchView *)(void *)(intptr_t)handle;
    runOnMainAsync(^{
        AVPlayerLayer *layer = (AVPlayerLayer *)view.layer;
        [layer.player pause];
        void (^cleanup)(void) = ^{
            layer.player = nil;
            [view removeFromSuperview];
        };
        if (fadeMs <= 0) {
            cleanup();
            return;
        }
        // Sign-in or the profile picker took over early. Continue from the visible opacity.
        float opacity = layer.presentationLayer ? layer.presentationLayer.opacity : layer.opacity;
        [layer removeAnimationForKey:@"launchFade"];
        view.alphaValue = opacity;
        [NSAnimationContext runAnimationGroup:^(NSAnimationContext *context) {
            context.duration = opacity * fadeMs / 1000.0;
            context.timingFunction = [CAMediaTimingFunction functionWithName:kCAMediaTimingFunctionEaseInEaseOut];
            view.animator.alphaValue = 0;
        } completionHandler:cleanup];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setMacosWindowFullscreen(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong windowViewPtr,
    jboolean fullscreen
) {
    JniAutoreleasePool pool;
    NSView *windowView = (__bridge NSView *)(void *)(intptr_t)windowViewPtr;
    if (!windowView) return;
    BOOL requestedFullscreen = fullscreen == JNI_TRUE;
    runOnMainAsync(^{
        NSWindow *window = windowView.window;
        if (!window) return;
        BOOL isFullscreen = (window.styleMask & NSWindowStyleMaskFullScreen) != 0;
        if (isFullscreen != requestedFullscreen) {
            [window toggleFullScreen:nil];
        }
    });
}

static jlong createNativePlayer(
    JNIEnv *env,
    jobject /* bridge */,
    jlong hostViewPtr,
    jstring sourceUrl,
    jobjectArray headerLines,
    jboolean playWhenReady,
    jlong initialPositionMs,
    jstring controlsPageUrl,
    jint decoderPriority,
    jboolean nvidiaRtxSuperResolutionEnabled,
    jobject eventSink,
    jdoubleArray embeddedBounds,
    bool staging = false
) {
    NSView *hostView = (__bridge NSView *)(void *)(intptr_t)hostViewPtr;
    if (!hostView) {
        throwJavaError(env, @"Unable to resolve the AWT host NSView for native playback.");
        return 0;
    }

    JavaVM *javaVm = nullptr;
    env->GetJavaVM(&javaVm);
    jobject eventSinkRef = nullptr;
    jmethodID eventMethod = nullptr;
    if (eventSink) {
        eventSinkRef = env->NewGlobalRef(eventSink);
        jclass eventSinkClass = env->GetObjectClass(eventSink);
        eventMethod = env->GetMethodID(eventSinkClass, "onPlayerEvent", "(Ljava/lang/String;D)V");
        env->DeleteLocalRef(eventSinkClass);
        if (!eventMethod) {
            if (eventSinkRef) {
                env->DeleteGlobalRef(eventSinkRef);
            }
            throwJavaError(env, @"Native player event sink is missing onPlayerEvent(String, Double).");
            return 0;
        }
    }

    std::string source = jstringToString(env, sourceUrl);
    std::string controls = jstringToString(env, controlsPageUrl);
    NSArray<NSString *> *headers = jstringArrayToNSArray(env, headerLines);
    std::array<double, 5> bounds = {0, 0, 1, 1, 0};
    if (embeddedBounds && env->GetArrayLength(embeddedBounds) >= 5) env->GetDoubleArrayRegion(embeddedBounds, 0, 5, bounds.data());
    __block NSView *embeddedContainer = nil;
    __block MpvWebPlayer *player = nil;
    __block NSString *error = nil;
    runOnMainSync(^{
        @try {
            NSView *playerHost = hostView;
            if (embeddedBounds) {
                CGFloat y = hostView.isFlipped ? bounds[1] : hostView.bounds.size.height - bounds[1] - bounds[3];
                embeddedContainer = [[NSView alloc] initWithFrame:NSMakeRect(bounds[0], y, bounds[2], bounds[3])];
                embeddedContainer.identifier = @"nuvio-embedded-player";
                embeddedContainer.wantsLayer = YES;
                embeddedContainer.layer.masksToBounds = YES;
                embeddedContainer.layer.cornerRadius = bounds[4];
                [hostView addSubview:embeddedContainer];
                playerHost = embeddedContainer;
            }
            player = [[MpvWebPlayer alloc]
                initWithHostView:playerHost
                    sourceUrl:[NSString stringWithUTF8String:source.c_str()]
                    headerLines:headers
                   playWhenReady:playWhenReady == JNI_TRUE
                initialPositionMs:initialPositionMs
                     controlsUrl:[NSString stringWithUTF8String:controls.c_str()]
                 decoderPriority:decoderPriority
                          javaVm:javaVm
                       eventSink:eventSinkRef
                     eventMethod:eventMethod
                         staging:staging];
            if (embeddedContainer) [player adoptEmbeddedContainer:embeddedContainer];
        } @catch (NSException *exception) {
            [embeddedContainer removeFromSuperview];
            error = exception.reason ?: exception.name;
        }
    });

    if (error) {
        if (eventSinkRef) {
            env->DeleteGlobalRef(eventSinkRef);
        }
        throwJavaError(env, error);
        return 0;
    }

    return registerPlayer(player);
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_create(
    JNIEnv *env, jobject bridge, jlong hostViewPtr, jstring sourceUrl, jobjectArray headerLines,
    jboolean playWhenReady, jlong initialPositionMs, jstring controlsPageUrl, jint decoderPriority,
    jboolean rtx, jboolean /*nvidiaRtxHdrEnabled*/, jobject eventSink
) {
    JniAutoreleasePool pool;
    return createNativePlayer(env, bridge, hostViewPtr, sourceUrl, headerLines, playWhenReady,
        initialPositionMs, controlsPageUrl, decoderPriority, rtx, eventSink, nullptr);
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_createStaging(
    JNIEnv *env, jobject bridge, jlong hostViewPtr, jstring sourceUrl, jobjectArray headerLines,
    jboolean playWhenReady, jlong initialPositionMs, jstring controlsPageUrl, jint decoderPriority,
    jboolean rtx, jobject eventSink
) {
    JniAutoreleasePool pool;
    return createNativePlayer(env, bridge, hostViewPtr, sourceUrl, headerLines, playWhenReady,
        initialPositionMs, controlsPageUrl, decoderPriority, rtx, eventSink, nullptr, true);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setStaging(JNIEnv *, jobject, jlong handle, jboolean staging) {
    JniAutoreleasePool pool;
    if (!handle) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainSync(^{ [player setStaging:staging == JNI_TRUE]; });
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_createEmbedded(
    JNIEnv *env, jobject bridge, jlong hostViewPtr, jstring sourceUrl, jobjectArray headerLines,
    jboolean playWhenReady, jlong initialPositionMs, jstring controlsPageUrl, jint decoderPriority,
    jboolean rtx, jobject eventSink, jdoubleArray bounds
) {
    JniAutoreleasePool pool;
    return createNativePlayer(env, bridge, hostViewPtr, sourceUrl, headerLines, playWhenReady,
        initialPositionMs, controlsPageUrl, decoderPriority, rtx, eventSink, bounds);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_updateEmbeddedBounds(
    JNIEnv *env, jobject, jlong handle, jdoubleArray input, jboolean visible
) {
    JniAutoreleasePool pool;
    if (!handle || !input || env->GetArrayLength(input) < 5) return;
    double values[5]; env->GetDoubleArrayRegion(input, 0, 5, values);
    // Copy into block storage; the JNI array is no longer valid when the UI block runs.
    NSArray<NSNumber *> *bounds = @[@(values[0]), @(values[1]), @(values[2]), @(values[3]), @(values[4])];
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        double copied[5]; for (int i = 0; i < 5; ++i) copied[i] = bounds[i].doubleValue;
        [player updateEmbeddedBounds:copied visible:visible == JNI_TRUE];
    });
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_videoFrameSignature(JNIEnv *, jobject, jlong handle) {
    JniAutoreleasePool pool;
    if (!handle) return 0;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return 0;
    return (jlong)[player videoFrameSignature];
}

extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_embeddedBounds(JNIEnv *env, jobject, jlong handle) {
    JniAutoreleasePool pool;
    __block NSRect frame = NSZeroRect;
    if (handle) {
        PlayerCall call(handle);
        MpvWebPlayer *player = call.player;
        if (player) runOnMainSync(^{ frame = [player embeddedFrame]; });
    }
    double values[] = {frame.origin.x, frame.origin.y, frame.size.width, frame.size.height};
    jdoubleArray result = env->NewDoubleArray(4); env->SetDoubleArrayRegion(result, 0, 4, values); return result;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_controlsOverlayAvailable(JNIEnv *, jobject, jlong handle) {
    JniAutoreleasePool pool;
    if (!handle) return JNI_FALSE;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return JNI_FALSE;
    __block BOOL available = NO;
    runOnMainSync(^{ available = [player controlsOverlayAvailable]; });
    return available ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setNativeControlsVisible(JNIEnv *, jobject, jlong handle, jboolean visible) {
    JniAutoreleasePool pool;
    if (!handle) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    // Compose invokes this from the EDT. Cocoa accessibility can be waiting for
    // that same EDT, so a synchronous main-thread dispatch would deadlock it.
    runOnMainAsync(^{ [player setNativeControlsVisible:visible == JNI_TRUE]; });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_dispose(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    MpvWebPlayer *player = unregisterPlayer(handle);
    if (!player) return;
    runOnMainSync(^{
        [player shutdown];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_updateControls(
    JNIEnv *env,
    jobject /* bridge */,
    jlong handle,
    jstring controlsJson
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    std::string controls = jstringToString(env, controlsJson);
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player updateControlsJson:[NSString stringWithUTF8String:controls.c_str()]];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_evaluateControlsScript(
    JNIEnv *env,
    jobject /* bridge */,
    jlong handle,
    jstring script
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    std::string text = jstringToString(env, script);
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player evaluateControlsScript:[NSString stringWithUTF8String:text.c_str()]];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setNowPlayingMetadata(
    JNIEnv *env,
    jobject /* bridge */,
    jlong handle,
    jstring title,
    jstring subtitle,
    jstring artworkUrl
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    std::string titleText = jstringToString(env, title);
    std::string subtitleText = jstringToString(env, subtitle);
    std::string url = jstringToString(env, artworkUrl);
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player setNowPlayingTitle:[NSString stringWithUTF8String:titleText.c_str()]
                          subtitle:[NSString stringWithUTF8String:subtitleText.c_str()]
                        artworkUrl:[NSString stringWithUTF8String:url.c_str()]];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_requestFocus(
    JNIEnv *,
    jobject,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player requestFocus];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_beginWindowDrag(
    JNIEnv *, jobject, jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setWindowResizable(
    JNIEnv *, jobject, jlong windowViewPtr, jboolean enabled
) {
    JniAutoreleasePool pool;
    // PiP takes the trailer tile's frame: 18pt continuous corners that clip the video layer
    // itself (CSS can only round the controls page).
    if (windowViewPtr == 0) return;
    NSView *view = (__bridge NSView *)(void *)(intptr_t)windowViewPtr;
    BOOL pip = enabled == JNI_TRUE;
    runOnMainAsync(^{
        NSWindow *window = view.window;
        NSView *content = window.contentView ?: view;
        if (!window) return;
        content.wantsLayer = YES;
        content.layer.cornerRadius = pip ? 18.0 : 0.0;
        if (@available(macOS 10.15, *)) {
            content.layer.cornerCurve = kCACornerCurveContinuous;
        }
        content.layer.masksToBounds = pip;
        window.opaque = !pip;
        window.backgroundColor = pip ? NSColor.clearColor : NSColor.blackColor;
        // A shadowed borderless window gets AppKit's light rim around it, which reads as a white
        // border; the trailer tile has none, so PiP drops the window shadow and rim.
        window.hasShadow = !pip;
        [window invalidateShadow];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setWindowAspectRatio(
    JNIEnv *, jobject, jlong windowViewPtr, jfloat ratio
) {
    JniAutoreleasePool pool;
    if (windowViewPtr == 0 || !(ratio > 0.0f)) return;
    NSView *view = (__bridge NSView *)(void *)(intptr_t)windowViewPtr;
    runOnMainAsync(^{
        view.window.contentAspectRatio = NSMakeSize(ratio, 1.0);
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_layoutNativeSubviews(
    JNIEnv *, jobject, jlong
) {
    JniAutoreleasePool pool;
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_reparentSurfaceNative(
    JNIEnv *env, jobject, jlong handle, jlong hostViewPtr
) {
    JniAutoreleasePool pool;
    if (handle == 0 || hostViewPtr == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) {
        throwJavaError(env, @"The player was released before its surface moved.");
        return;
    }
    NSView *hostView = (__bridge NSView *)(void *)(intptr_t)hostViewPtr;
    // AWT can query Java focus while the PiP window becomes key. Its main thread
    // then waits in AWTRunLoopMode for the EDT, which is waiting here. GCD's main
    // queue is not serviced in that mode; schedule the move in AWT's loop too.
    // Keep the move synchronous so the old window is not disposed before it ends.
    [player performSelectorOnMainThread:@selector(reparentSurfaceToHostView:)
                            withObject:hostView
                         waitUntilDone:YES
                                 modes:@[NSRunLoopCommonModes, @"AWTRunLoopMode"]];
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setPaused(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jboolean paused
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player setPaused:paused == JNI_TRUE];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_seekTo(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jlong positionMs
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player seekToMilliseconds:positionMs];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_seekBy(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jlong offsetMs
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player seekByMilliseconds:offsetMs];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setSpeed(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jfloat speed
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player setSpeed:speed];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_adjustVolume(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jfloat delta
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player adjustVolume:delta];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setVolume(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jfloat level
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player setVolume:level];
    });
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_durationMs(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return 0;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return 0;
    return [player durationMs];
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_positionMs(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return 0;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return 0;
    return [player positionMs];
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_bufferedPositionMs(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return 0;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return 0;
    return [player bufferedPositionMs];
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_isLoading(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return JNI_TRUE;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return JNI_TRUE;
    return [player isLoading] ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_isEnded(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return JNI_FALSE;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return JNI_FALSE;
    return [player isEnded] ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_renderedFrameCount(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return 0;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return 0;
    return (jlong)[player renderedFrameCount];
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_isPaused(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return JNI_TRUE;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return JNI_TRUE;
    return [player isPaused] ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_speed(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return 1.0f;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return 1.0f;
    return (jfloat)[player speed];
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_volume(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return 1.0f;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return 1.0f;
    return (jfloat)[player volume];
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setResizeMode(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jint mode
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player setResizeMode:(int)mode];
    });
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_audioTracksJson(
    JNIEnv *env,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return env->NewStringUTF("[]");
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return env->NewStringUTF("[]");
    NSString *json = [player audioTracksJson] ?: @"[]";
    return javaString(env, json);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_stringProperty(
    JNIEnv *env,
    jobject /* bridge */,
    jlong handle,
    jstring name
) {
    JniAutoreleasePool pool;
    if (handle == 0 || name == nullptr) return env->NewStringUTF("");
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return env->NewStringUTF("");
    const char *chars = env->GetStringUTFChars(name, nullptr);
    NSString *value = [player stringProperty:chars fallback:@""];
    env->ReleaseStringUTFChars(name, chars);
    return javaString(env, value);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_subtitleTracksJson(
    JNIEnv *env,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return env->NewStringUTF("[]");
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return env->NewStringUTF("[]");
    NSString *json = [player subtitleTracksJson] ?: @"[]";
    return javaString(env, json);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_selectAudioTrack(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jint trackId
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player selectAudioTrackId:(int)trackId];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setAudioLanguages(
    JNIEnv *env,
    jobject /* bridge */,
    jlong handle,
    jstring languages
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    NSString *value = [NSString stringWithUTF8String:jstringToString(env, languages).c_str()] ?: @"";
    runOnMainAsync(^{
        [player setAudioLanguages:value];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_selectSubtitleTrack(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jint trackId
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player selectSubtitleTrackId:(int)trackId];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_addSubtitleUrl(
    JNIEnv *env,
    jobject /* bridge */,
    jlong handle,
    jstring url
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    std::string subtitleUrl = jstringToString(env, url);
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player addSubtitleUrl:[NSString stringWithUTF8String:subtitleUrl.c_str()]];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_clearExternalSubtitles(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player removeExternalSubtitles];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_clearExternalSubtitlesAndSelect(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jint trackId
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player removeExternalSubtitlesAndSelect:(int)trackId];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setSubtitleVisible(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jboolean visible
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player setSubtitleVisible:visible == JNI_TRUE];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setSubtitleDelayMs(
    JNIEnv * /* env */,
    jobject /* bridge */,
    jlong handle,
    jint delayMs
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player setSubtitleDelayMs:(int)delayMs];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_applySubtitleStyle(
    JNIEnv *env,
    jobject /* bridge */,
    jlong handle,
    jstring textColor,
    jstring backgroundColor,
    jstring outlineColor,
    jfloat outlineSize,
    jboolean bold,
    jfloat fontSize,
    jint subPos,
    jboolean useLibass,
    jboolean stripSdh
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    std::string text = jstringToString(env, textColor);
    std::string background = jstringToString(env, backgroundColor);
    std::string outline = jstringToString(env, outlineColor);
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player applySubtitleStyleWithTextColor:[NSString stringWithUTF8String:text.c_str()]
                                backgroundColor:[NSString stringWithUTF8String:background.c_str()]
                                    outlineColor:[NSString stringWithUTF8String:outline.c_str()]
                                     outlineSize:(double)outlineSize
                                            bold:bold == JNI_TRUE
                                        fontSize:(double)fontSize
                                          subPos:(int)subPos
                                       useLibass:useLibass == JNI_TRUE
                                        stripSdh:stripSdh == JNI_TRUE];
    });
}

// Experimental YouTube backend: owns only a bounded WebView, never an mpv
// instance. App identity follows YouTube's documented desktop Referer contract.
// WKDownload owns the transfer independently of the trailer's WebView lifetime.
static NSMutableSet *nuvioYouTubeDownloads;
@interface NuvioYouTubeDownload : NSObject <WKDownloadDelegate>
@property(nonatomic, strong) WKDownload *download;
@property(nonatomic, strong) NSURL *testDestination;
+ (void)adopt:(WKDownload *)download destination:(NSURL *)destination;
+ (void)adopt:(WKDownload *)download;
@end
@implementation NuvioYouTubeDownload
+ (void)adopt:(WKDownload *)download { [self adopt:download destination:nil]; }
+ (void)adopt:(WKDownload *)download destination:(NSURL *)destination {
    if (!nuvioYouTubeDownloads) nuvioYouTubeDownloads = [NSMutableSet new];
    NuvioYouTubeDownload *owner = [NuvioYouTubeDownload new];
    owner.download = download; owner.testDestination = destination; download.delegate = owner;
    [nuvioYouTubeDownloads addObject:owner];
}
- (void)download:(WKDownload *)download decideDestinationUsingResponse:(NSURLResponse *)response suggestedFilename:(NSString *)filename completionHandler:(void (^)(NSURL *))completionHandler {
    if (_testDestination) { completionHandler(_testDestination); return; }
    NSSavePanel *panel = [NSSavePanel savePanel];
    panel.nameFieldStringValue = filename.lastPathComponent.length ? filename.lastPathComponent : @"download";
    panel.canCreateDirectories = YES;
    void (^finish)(NSModalResponse) = ^(NSModalResponse result) {
        completionHandler(result == NSModalResponseOK ? panel.URL : nil);
        if (result != NSModalResponseOK) [nuvioYouTubeDownloads removeObject:self];
    };
    if (download.webView.window) [panel beginSheetModalForWindow:download.webView.window completionHandler:finish];
    else [panel beginWithCompletionHandler:finish];
}
- (void)downloadDidFinish:(WKDownload *)download {
    download.delegate = nil; [nuvioYouTubeDownloads removeObject:self];
}
- (void)download:(WKDownload *)download didFailWithError:(NSError *)error resumeData:(NSData *)resumeData {
    NSWindow *window = download.webView.window;
    if (window && error.code != NSURLErrorCancelled) {
        NSAlert *alert = [NSAlert new]; alert.messageText = @"Download failed";
        alert.informativeText = error.localizedDescription;
        [alert beginSheetModalForWindow:window completionHandler:nil];
    }
    download.delegate = nil; [nuvioYouTubeDownloads removeObject:self];
}
@end

@interface NuvioYouTubePlayer : NSObject <WKScriptMessageHandler, WKNavigationDelegate, WKUIDelegate>
@property(nonatomic, strong) NSView *container;
@property(nonatomic, strong) WKWebView *webView;
@property(nonatomic, strong) id keyMonitor;
@property(nonatomic) JavaVM *javaVm;
@property(nonatomic) jobject sink;
@property(nonatomic) jmethodID eventMethod;
@property(nonatomic) BOOL closed;
@property(nonatomic) BOOL editing;
@property(nonatomic) NSTimeInterval lastUserInteraction;
@property(nonatomic) NSTimeInterval contextTime;
@property(nonatomic, copy) NSString *contextLink;
@property(nonatomic, copy) NSString *contextImage;
- (void)focusPlayer;
- (void)routeURL:(NSURL *)url external:(BOOL)external;
- (void)emit:(NSString *)type value:(double)value;
- (void)close;
@end

@implementation NuvioYouTubePlayer
- (void)emit:(NSString *)type value:(double)value {
    if (_closed || !_sink || !_javaVm) return;
    JNIEnv *env = nullptr;
    bool attached = _javaVm->GetEnv((void **)&env, JNI_VERSION_1_6) != JNI_OK;
    if (attached && _javaVm->AttachCurrentThread((void **)&env, nullptr) != JNI_OK) return;
    std::vector<jchar> characters(type.length);
    [type getCharacters:(unichar *)characters.data() range:NSMakeRange(0, type.length)];
    jstring event = env->NewString(characters.data(), (jsize)characters.size());
    env->CallVoidMethod(_sink, _eventMethod, event, (jdouble)value);
    env->DeleteLocalRef(event);
    if (env->ExceptionCheck()) env->ExceptionClear();
    if (attached) _javaVm->DetachCurrentThread();
}
- (void)focusPlayer {
    if (_closed || _container.hidden || !_container.window.isKeyWindow) return;
    [_container.window makeFirstResponder:_webView];
    [_webView evaluateJavaScript:@"window.focusYouTube && window.focusYouTube()" completionHandler:nil];
}
- (void)routeURL:(NSURL *)url external:(BOOL)external {
    if (_closed || !url || !([url.scheme.lowercaseString isEqual:@"https"] || [url.scheme.lowercaseString isEqual:@"http"])) return;
    if (getenv("NUVIO_YOUTUBE_DEBUG")) NSLog(@"[YouTubeEmbed] navigate host=%@ external=%d", url.host, external);
    [self emit:[@"link:" stringByAppendingString:url.absoluteString] value:external ? 1 : 0];
}
- (BOOL)isContextURL:(NSURL *)url {
    return [NSDate timeIntervalSinceReferenceDate] - _contextTime < 30 &&
        ([url.absoluteString isEqual:_contextLink] || [url.absoluteString isEqual:_contextImage]);
}
- (void)userContentController:(WKUserContentController *)controller didReceiveScriptMessage:(WKScriptMessage *)message {
    if (_closed || ![message.body isKindOfClass:NSDictionary.class]) return;
    NSDictionary *body = (NSDictionary *)message.body;
    NSString *type = body[@"type"];
    NSNumber *value = body[@"value"];
    if (![type isKindOfClass:NSString.class]) return;
    if (getenv("NUVIO_YOUTUBE_DEBUG") && ![type isEqual:@"time"]) NSLog(@"[YouTubeEmbed] message=%@", [type componentsSeparatedByString:@":"].firstObject);
    if (getenv("NUVIO_YOUTUBE_DEBUG") && ([type hasPrefix:@"interactionReady:"] || [type hasPrefix:@"gestureDebug:"])) NSLog(@"[YouTubeEmbed] %@",type);
    BOOL recentUser = [NSDate timeIntervalSinceReferenceDate] - _lastUserInteraction < 1.0;
    if (([type isEqual:@"link"] || [type isEqual:@"menuContext"] || [type isEqual:@"toggleFullscreen"]) && !recentUser) return;
    if ([type isEqual:@"link"] && [body[@"url"] isKindOfClass:NSString.class]) {
        NSURL *url = [NSURL URLWithString:body[@"url"]];
        if ([url.scheme.lowercaseString isEqual:@"https"] || [url.scheme.lowercaseString isEqual:@"http"])
            [self emit:[@"link:" stringByAppendingString:url.absoluteString] value:value.doubleValue];
        return;
    }
    if ([type isEqual:@"menuContext"]) {
        _contextLink = [body[@"link"] isKindOfClass:NSString.class] ? body[@"link"] : nil;
        _contextImage = [body[@"image"] isKindOfClass:NSString.class] ? body[@"image"] : nil;
        _contextTime = [NSDate timeIntervalSinceReferenceDate]; return;
    }
    if ([type isEqual:@"editing"]) { _editing = value.boolValue; return; }
    if ([type isEqual:@"apiReady"]) [self focusPlayer];
    if ([value isKindOfClass:NSNumber.class]) [self emit:type value:value.doubleValue];
}
- (void)webView:(WKWebView *)webView didFailProvisionalNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    if (error.code != NSURLErrorCancelled) [self emit:@"error" value:5];
}
- (void)webView:(WKWebView *)webView decidePolicyForNavigationAction:(WKNavigationAction *)action decisionHandler:(void (^)(WKNavigationActionPolicy))decisionHandler {
    if (@available(macOS 11.3, *)) {
        if (action.shouldPerformDownload) { decisionHandler(WKNavigationActionPolicyDownload); return; }
    }
    // A nil target is routed once by WKUIDelegate's new-window callback.
    if (!action.targetFrame) { decisionHandler(WKNavigationActionPolicyAllow); return; }
    BOOL context = [self isContextURL:action.request.URL];
    BOOL user = context || [NSDate timeIntervalSinceReferenceDate] - _lastUserInteraction < 1.0;
    NSString *host = action.request.URL.host.lowercaseString;
    BOOL watchPage = ([host isEqual:@"youtube.com"] || [host hasSuffix:@".youtube.com"]) && [action.request.URL.path isEqual:@"/watch"];
    if (action.navigationType == WKNavigationTypeLinkActivated || context || watchPage) {
        if (user) [self routeURL:action.request.URL external:context];
        decisionHandler(WKNavigationActionPolicyCancel); return;
    }
    decisionHandler(WKNavigationActionPolicyAllow);
}
- (WKWebView *)webView:(WKWebView *)webView createWebViewWithConfiguration:(WKWebViewConfiguration *)configuration forNavigationAction:(WKNavigationAction *)action windowFeatures:(WKWindowFeatures *)features {
    BOOL context = [self isContextURL:action.request.URL];
    // WebKit classifies native context-menu Open Image/Link actions as link
    // activations even when no DOM anchor/image supplied context information.
    BOOL user = context || action.navigationType == WKNavigationTypeLinkActivated || [NSDate timeIntervalSinceReferenceDate] - _lastUserInteraction < 1.0;
    if (user) {
        if (@available(macOS 11.3, *)) {
            if (action.shouldPerformDownload) {
                [webView startDownloadUsingRequest:action.request completionHandler:^(WKDownload *download) { [NuvioYouTubeDownload adopt:download]; }];
                return nil;
            }
        }
        [self routeURL:action.request.URL external:context];
    }
    return nil;
}
- (void)webView:(WKWebView *)webView navigationAction:(WKNavigationAction *)action didBecomeDownload:(WKDownload *)download {
    [NuvioYouTubeDownload adopt:download];
}
- (void)webView:(WKWebView *)webView navigationResponse:(WKNavigationResponse *)response didBecomeDownload:(WKDownload *)download {
    [NuvioYouTubeDownload adopt:download];
}
- (void)close {
    if (_closed) return;
    _closed = YES;
    if (_keyMonitor) [NSEvent removeMonitor:_keyMonitor];
    _keyMonitor = nil;
    // Removing a focused WKContentView leaves Cocoa's responder outside AWT.
    // Return focus before detaching it so Compose receives Escape in the error UI.
    NSWindow *window = _container.window;
    NSResponder *responder = window.firstResponder;
    if ([responder isKindOfClass:NSView.class] && [(NSView *)responder isDescendantOf:_container]) {
        [window makeFirstResponder:_container.superview];
    }
    [_webView stopLoading];
    [_webView.configuration.userContentController removeScriptMessageHandlerForName:@"youtube"];
    _webView.navigationDelegate = nil; _webView.UIDelegate = nil;
    [_webView loadHTMLString:@"" baseURL:nil];
    [_webView removeFromSuperview]; _webView = nil;
    [_container removeFromSuperview]; _container = nil;
    if (_sink && _javaVm) {
        JNIEnv *env = nullptr;
        bool attached = _javaVm->GetEnv((void **)&env, JNI_VERSION_1_6) != JNI_OK;
        if (!attached || _javaVm->AttachCurrentThread((void **)&env, nullptr) == JNI_OK) {
            env->DeleteGlobalRef(_sink);
            if (attached) _javaVm->DetachCurrentThread();
        }
    }
    _sink = nullptr; _javaVm = nullptr;
}
@end

static void layoutYouTube(NuvioYouTubePlayer *player, NSView *parent, NSArray<NSNumber *> *bounds, BOOL visible) {
    if (player.closed || !parent) return;
    BOOL refocus = player.container.hidden || player.container.superview != parent;
    if (player.container.superview != parent) {
        [player.container removeFromSuperview];
        [parent addSubview:player.container positioned:NSWindowAbove relativeTo:nil];
    }
    double x = bounds[0].doubleValue, y = bounds[1].doubleValue;
    double w = MAX(1, bounds[2].doubleValue), h = MAX(1, bounds[3].doubleValue);
    if (!parent.isFlipped) y = parent.bounds.size.height - y - h;
    player.container.frame = NSMakeRect(x, y, w, h);
    player.container.layer.cornerRadius = bounds[4].doubleValue;
    player.container.hidden = !visible;
    player.webView.frame = player.container.bounds;
    if (visible && refocus) [player focusPlayer];
}
static NSArray<NSNumber *> *youtubeBoundsArray(JNIEnv *env, jdoubleArray input) {
    double values[5] = {0,0,1,1,0};
    if (input && env->GetArrayLength(input) >= 5) env->GetDoubleArrayRegion(input,0,5,values);
    return @[@(values[0]),@(values[1]),@(values[2]),@(values[3]),@(values[4])];
}

// Keep Escape scoped to the presentation window even after a failed WebView
// retires its native view and playback monitor. No view or product window is made.
extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_trailer_YouTubeNativeBridge_createEscapeMonitor(JNIEnv *env, jobject, jlong parentPtr, jobject sink) {
    JniAutoreleasePool pool;
    JavaVM *javaVm; env->GetJavaVM(&javaVm);
    jobject globalSink = env->NewGlobalRef(sink);
    jclass cls = env->GetObjectClass(sink);
    jmethodID method = env->GetMethodID(cls, "onPlayerEvent", "(Ljava/lang/String;D)V");
    env->DeleteLocalRef(cls);
    __block NuvioYouTubePlayer *owner;
    runOnMainSync(^{
        owner = [NuvioYouTubePlayer new];
        owner.javaVm = javaVm; owner.sink = globalSink; owner.eventMethod = method;
        NSView *parent = (__bridge NSView *)(void *)(intptr_t)parentPtr;
        __weak NSWindow *window = parent.window;
        __weak NuvioYouTubePlayer *weakOwner = owner;
        owner.keyMonitor = [NSEvent addLocalMonitorForEventsMatchingMask:NSEventMaskKeyDown handler:^NSEvent *(NSEvent *event) {
            NuvioYouTubePlayer *strongOwner = weakOwner;
            if (strongOwner && !strongOwner.closed && window && event.window == window && event.keyCode == 53) {
                [strongOwner emit:@"escape" value:0]; return nil;
            }
            return event;
        }];
    });
    return (jlong)(intptr_t)(__bridge_retained void *)owner;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_trailer_YouTubeNativeBridge_create(JNIEnv *env, jobject, jlong parentPtr, jdoubleArray input, jstring videoId, jboolean controls, jboolean muted, jdouble startSeconds, jstring interactionsScript, jobject sink) {
    JniAutoreleasePool pool;
    JavaVM *javaVm; env->GetJavaVM(&javaVm);
    jobject globalSink = env->NewGlobalRef(sink);
    jclass cls = env->GetObjectClass(sink);
    jmethodID eventMethod = env->GetMethodID(cls, "onPlayerEvent", "(Ljava/lang/String;D)V");
    env->DeleteLocalRef(cls);
    NSString *key = [NSString stringWithUTF8String:jstringToString(env,videoId).c_str()];
    NSArray<NSNumber *> *bounds = youtubeBoundsArray(env,input);
    NSString *interactions = [NSString stringWithUTF8String:jstringToString(env,interactionsScript).c_str()];
    __block NuvioYouTubePlayer *player;
    runOnMainSync(^{
        player = [NuvioYouTubePlayer new];
        player.javaVm = javaVm; player.sink = globalSink; player.eventMethod = eventMethod;
        player.container = [NSView new];
        player.container.identifier = @"nuvio-youtube-embed";
        player.container.wantsLayer = YES; player.container.layer.masksToBounds = YES;
        WKWebViewConfiguration *config = [WKWebViewConfiguration new];
        config.websiteDataStore = [WKWebsiteDataStore nonPersistentDataStore];
        config.mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypeNone;
        config.preferences.javaScriptCanOpenWindowsAutomatically = NO;
        [config.userContentController addScriptMessageHandler:player name:@"youtube"];
        NSString *interactionSource = [[NSString stringWithFormat:@"window.__nuvioDoubleClickInterval=%f;\n",NSEvent.doubleClickInterval*1000] stringByAppendingString:interactions];
        if (getenv("NUVIO_YOUTUBE_DEBUG")) interactionSource = [@"window.__nuvioYouTubeDebug=true;\n" stringByAppendingString:interactionSource];
        [config.userContentController addUserScript:[[WKUserScript alloc] initWithSource:interactionSource injectionTime:WKUserScriptInjectionTimeAtDocumentStart forMainFrameOnly:NO]];
        player.webView = [[WKWebView alloc] initWithFrame:NSZeroRect configuration:config];
        player.webView.navigationDelegate = player; player.webView.UIDelegate = player;
        [player.container addSubview:player.webView];
        NSView *parent = (__bridge NSView *)(void *)(intptr_t)parentPtr;
        useSrgbWindowColorSpace(parent.window);
        layoutYouTube(player,parent,bounds,YES);
        NSString *identity = [NSString stringWithFormat:@"https://%@", NSBundle.mainBundle.bundleIdentifier ?: @"com.nuvio.media"];
        NSString *html = @R"HTML(<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin"><style>html,body,#player{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head><body><div id="player"></div><script>
var player,apiReady=false,wantsPlay=true,wantsMute=__MUTE__;
function send(type,value){window.webkit.messageHandlers.youtube.postMessage({type:type,value:Number(value)||0});}
function publishVideo(){var d=player.getVideoData();if(d.video_id)send('video:'+d.video_id,0);if(d.title)send('title:'+d.title,0);}
window.focusYouTube=function(){if(apiReady)player.getIframe().focus();};
window.configureYouTube=function(play,mute){wantsPlay=play;wantsMute=mute;if(apiReady){mute?player.mute():player.unMute();play?player.playVideo():player.pauseVideo();}};
window.pauseYouTube=function(){wantsPlay=false;if(apiReady)player.pauseVideo();};
window.loadYouTubeVideo=function(id){if(apiReady){wantsPlay=true;send('video:'+id,0);player.loadVideoById(id);}};
window.youTubeShortcut=function(key){
 if(key==='space'){wantsPlay=apiReady?![1,3].includes(player.getPlayerState()):!wantsPlay;if(apiReady)wantsPlay?player.playVideo():player.pauseVideo();}
 else if(apiReady){var delta=key==='left'?-5:5;player.seekTo(Math.max(0,Math.min(player.getDuration(),player.getCurrentTime()+delta)),true);}
};
function onYouTubeIframeAPIReady(){player=new YT.Player('player',{videoId:'__VIDEO__',width:'100%',height:'100%',playerVars:{autoplay:1,controls:__CONTROLS__,playsinline:1,fs:0,cc_load_policy:0,origin:'__ORIGIN__',start:__START__},events:{onReady:function(){apiReady=true;configureYouTube(wantsPlay,wantsMute);publishVideo();focusYouTube();send('apiReady',1);},onStateChange:function(e){if(e.data===1)publishVideo();send('state',e.data);},onError:function(e){send('error',e.data);},onAutoplayBlocked:function(){send('blocked',1);}}});}
setInterval(function(){if(apiReady)send('time',player.getCurrentTime());},250);
</script><script src="https://www.youtube.com/iframe_api"></script></body></html>)HTML";
        html = [html stringByReplacingOccurrencesOfString:@"__VIDEO__" withString:key];
        html = [html stringByReplacingOccurrencesOfString:@"__MUTE__" withString:muted ? @"true" : @"false"];
        html = [html stringByReplacingOccurrencesOfString:@"__CONTROLS__" withString:controls ? @"1" : @"0"];
        html = [html stringByReplacingOccurrencesOfString:@"__ORIGIN__" withString:identity];
        html = [html stringByReplacingOccurrencesOfString:@"__START__" withString:[NSString stringWithFormat:@"%d", (int)MAX(0,startSeconds)]];
        [player.webView loadHTMLString:html baseURL:[NSURL URLWithString:identity]];
        if (controls) {
            __weak NuvioYouTubePlayer *weakPlayer = player;
            player.keyMonitor = [NSEvent addLocalMonitorForEventsMatchingMask:(NSEventMaskKeyDown | NSEventMaskLeftMouseDown | NSEventMaskRightMouseDown) handler:^NSEvent *(NSEvent *event) {
                NuvioYouTubePlayer *strongPlayer = weakPlayer;
                if (!strongPlayer || strongPlayer.closed || strongPlayer.container.hidden || event.window != strongPlayer.container.window) return event;
                if (event.type != NSEventTypeKeyDown) {
                    NSPoint point = [strongPlayer.container convertPoint:event.locationInWindow fromView:nil];
                    BOOL inside = NSPointInRect(point,strongPlayer.container.bounds);
                    if (getenv("NUVIO_YOUTUBE_DEBUG")) NSLog(@"[YouTubeEmbed] mouse inside=%d clicks=%ld", inside, (long)event.clickCount);
                    if (inside) strongPlayer.lastUserInteraction = [NSDate timeIntervalSinceReferenceDate];
                    return event;
                }
                strongPlayer.lastUserInteraction = [NSDate timeIntervalSinceReferenceDate];
                if (event.keyCode == 53) { [strongPlayer emit:@"escape" value:0]; return nil; }
                if (strongPlayer.editing || (event.modifierFlags & (NSEventModifierFlagCommand | NSEventModifierFlagControl | NSEventModifierFlagOption))) return event;
                NSString *key = event.keyCode == 49 ? @"space" : event.keyCode == 123 ? @"left" : event.keyCode == 124 ? @"right" : nil;
                if ([event.charactersIgnoringModifiers.lowercaseString isEqual:@"f"]) {
                    if (!event.isARepeat) [strongPlayer emit:@"toggleFullscreen" value:0];
                    return nil;
                }
                if (key) {
                    if (![key isEqual:@"space"] || !event.isARepeat) {
                        NSString *script = [NSString stringWithFormat:@"window.youTubeShortcut && window.youTubeShortcut('%@')",key];
                        [strongPlayer.webView evaluateJavaScript:script completionHandler:nil];
                    }
                    return nil;
                }
                return event;
            }];
        }
    });
    return (jlong)(intptr_t)(__bridge_retained void *)player;
}
extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_trailer_YouTubeNativeBridge_layout(JNIEnv *env,jobject,jlong handle,jlong parentPtr,jdoubleArray input,jboolean visible) {
    JniAutoreleasePool pool;
    if (!handle) return;
    NuvioYouTubePlayer *player = (__bridge NuvioYouTubePlayer *)(void *)(intptr_t)handle;
    NSArray<NSNumber *> *bounds = youtubeBoundsArray(env,input);
    NSView *parent = (__bridge NSView *)(void *)(intptr_t)parentPtr;
    runOnMainAsync(^{layoutYouTube(player,parent,bounds,visible);});
}
extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_trailer_YouTubeNativeBridge_configure(JNIEnv *,jobject,jlong handle,jboolean play,jboolean muted) {
    JniAutoreleasePool pool;
    if (!handle) return;
    NuvioYouTubePlayer *player = (__bridge NuvioYouTubePlayer *)(void *)(intptr_t)handle;
    NSString *script = [NSString stringWithFormat:@"window.configureYouTube && window.configureYouTube(%@,%@)",play ? @"true":@"false",muted ? @"true":@"false"];
    runOnMainAsync(^{if (!player.closed) [player.webView evaluateJavaScript:script completionHandler:nil];});
}
extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_trailer_YouTubeNativeBridge_close(JNIEnv *,jobject,jlong handle) {
    JniAutoreleasePool pool;
    if (!handle) return;
    NuvioYouTubePlayer *player = (__bridge_transfer NuvioYouTubePlayer *)(void *)(intptr_t)handle;
    runOnMainAsync(^{[player close];});
}
extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_nuvio_app_features_trailer_YouTubeNativeBridge_bounds(JNIEnv *env,jobject,jlong handle) {
    JniAutoreleasePool pool;
    __block NSRect rect = NSZeroRect;
    if (handle) {
        NuvioYouTubePlayer *player = (__bridge NuvioYouTubePlayer *)(void *)(intptr_t)handle;
        runOnMainSync(^{rect=player.container.frame;});
    }
    double values[]={rect.origin.x,rect.origin.y,rect.size.width,rect.size.height};
    jdoubleArray result=env->NewDoubleArray(4);env->SetDoubleArrayRegion(result,0,4,values);return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_trailer_YouTubeNativeBridge_loadVideo(JNIEnv *env,jobject,jlong handle,jstring videoId) {
    JniAutoreleasePool pool;
    if (!handle) return;
    NuvioYouTubePlayer *player = (__bridge NuvioYouTubePlayer *)(void *)(intptr_t)handle;
    NSString *key = [NSString stringWithUTF8String:jstringToString(env,videoId).c_str()];
    if (key.length != 11 || [key rangeOfCharacterFromSet:[[NSCharacterSet characterSetWithCharactersInString:@"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-"] invertedSet]].location != NSNotFound) return;
    NSString *script = [NSString stringWithFormat:@"window.loadYouTubeVideo && window.loadYouTubeVideo('%@')",key];
    runOnMainAsync(^{if (!player.closed) [player.webView evaluateJavaScript:script completionHandler:nil];});
}

// Native integration fixture: invokes WebKit's real download engine and delegate,
// using a test-selected destination instead of interacting with a save panel.
extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_trailer_YouTubeNativeBridge_downloadFixture(JNIEnv *env,jobject,jlong handle,jstring sourceUrl,jstring destinationPath) {
    JniAutoreleasePool pool;
    if (!handle) return;
    NuvioYouTubePlayer *player = (__bridge NuvioYouTubePlayer *)(void *)(intptr_t)handle;
    NSURL *url = [NSURL URLWithString:[NSString stringWithUTF8String:jstringToString(env,sourceUrl).c_str()]];
    NSURL *destination = [NSURL fileURLWithPath:[NSString stringWithUTF8String:jstringToString(env,destinationPath).c_str()]];
    runOnMainAsync(^{
        if (!player.closed) [player.webView startDownloadUsingRequest:[NSURLRequest requestWithURL:url] completionHandler:^(WKDownload *download) {
            [NuvioYouTubeDownload adopt:download destination:destination];
        }];
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_trailer_YouTubeNativeBridge_pause(JNIEnv *,jobject,jlong handle) {
    JniAutoreleasePool pool;
    if (!handle) return;
    NuvioYouTubePlayer *player = (__bridge NuvioYouTubePlayer *)(void *)(intptr_t)handle;
    runOnMainAsync(^{if (!player.closed) [player.webView evaluateJavaScript:@"window.pauseYouTube && window.pauseYouTube()" completionHandler:nil];});
}

// Keeps the player's call in flight while quality_bridge.h uses its mpv handle, so dispose
// cannot destroy that handle under it (NUVIO-BUG-125).
class QualityMpv {
public:
    explicit QualityMpv(jlong handle) : call_(handle), mpv_(call_.player ? [call_.player qualityHandle] : nullptr) {}
    operator mpv_handle *() const { return mpv_; }
private:
    PlayerCall call_;
    mpv_handle *mpv_;
};

static QualityMpv qualityActiveMpv(jlong handle) {
    return QualityMpv(handle);
}
#define Q_CREATE mpv_create
#define Q_OPTION mpv_set_option_string
#define Q_INITIALIZE mpv_initialize
#define Q_DESTROY mpv_terminate_destroy
#define Q_GET mpv_get_property
#define Q_SET mpv_set_property_string
#define Q_FREE mpv_free
#define Q_COMMAND mpv_command
#define Q_WAIT mpv_wait_event
#define Q_WAKEUP mpv_wakeup
#include "../shared/quality_bridge.h"
#include "../shared/seek_thumbnailer.h"
extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setSubtitleAppearance(
    JNIEnv *env,
    jobject /* bridge */,
    jlong handle,
    jstring font,
    jstring fontsDir,
    jstring shadowColor,
    jfloat shadowOffset,
    jfloat shadowBlur
) {
    JniAutoreleasePool pool;
    if (handle == 0) return;
    std::string fontName = jstringToString(env, font);
    std::string dir = jstringToString(env, fontsDir);
    std::string shadow = jstringToString(env, shadowColor);
    PlayerCall call(handle);
    MpvWebPlayer *player = call.player;
    if (!player) return;
    runOnMainAsync(^{
        [player applySubtitleAppearanceWithFont:[NSString stringWithUTF8String:fontName.c_str()]
                                       fontsDir:[NSString stringWithUTF8String:dir.c_str()]
                                    shadowColor:[NSString stringWithUTF8String:shadow.c_str()]
                                   shadowOffset:(double)shadowOffset
                                     shadowBlur:(double)shadowBlur];
    });
}
