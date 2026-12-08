// Virtual screen of the end to end tests on macOS: the equivalent of Xvnc on Linux. A display of W x H pixels that no
// physical screen shows, made with the private CGVirtualDisplay API of CoreGraphics (the one of DeskPad, BetterDisplay),
// alive while this process runs (killed: the display goes away). The windows put on it are composed by the WindowServer
// as on any screen: screencapture and the screen grab of ffmpeg (avfoundation) see them, nothing appears on the screens
// of the user.
//
//   virtual_display [width height]      prints: SCREEN <display id> <x> <y> <width> <height>  (global points)
//
// Built by run_e2e.sh: clang -fobjc-arc -framework Foundation -framework CoreGraphics virtual_display.m -o virtual_display
#import <Foundation/Foundation.h>
#import <CoreGraphics/CoreGraphics.h>
#include <signal.h>

// The private classes of CoreGraphics (no public header)
@class CGVirtualDisplay;

@interface CGVirtualDisplayDescriptor : NSObject
@property(retain, nonatomic) dispatch_queue_t queue;
@property(retain, nonatomic) NSString *name;
@property(nonatomic) unsigned int maxPixelsHigh;
@property(nonatomic) unsigned int maxPixelsWide;
@property(nonatomic) CGSize sizeInMillimeters;
@property(nonatomic) unsigned int serialNum;
@property(nonatomic) unsigned int productID;
@property(nonatomic) unsigned int vendorID;
@property(copy, nonatomic) void (^terminationHandler)(id, CGVirtualDisplay *);
@end

@interface CGVirtualDisplayMode : NSObject
- (instancetype)initWithWidth:(unsigned int)width height:(unsigned int)height refreshRate:(double)refreshRate;
@end

@interface CGVirtualDisplaySettings : NSObject
@property(retain, nonatomic) NSArray *modes;
@property(nonatomic) unsigned int hiDPI;
@end

@interface CGVirtualDisplay : NSObject
@property(readonly, nonatomic) unsigned int displayID;
- (instancetype)initWithDescriptor:(CGVirtualDisplayDescriptor *)descriptor;
- (BOOL)applySettings:(CGVirtualDisplaySettings *)settings;
@end

static void quit(int aSig) {
	exit(0);
}

int main(int argc, const char *argv[]) {
	@autoreleasepool {
		unsigned int aW = argc > 2 ? (unsigned int)atoi(argv[1]) : 1920;
		unsigned int aH = argc > 2 ? (unsigned int)atoi(argv[2]) : 1080;
		CGVirtualDisplayDescriptor *aD = [[CGVirtualDisplayDescriptor alloc] init];
		aD.queue = dispatch_get_main_queue();
		aD.name = @"3Denlive e2e";
		aD.maxPixelsWide = aW;
		aD.maxPixelsHigh = aH;
		// 96 dpi
		aD.sizeInMillimeters = CGSizeMake(aW*25.4/96.0, aH*25.4/96.0);
		aD.vendorID = 0x3de;
		aD.productID = 0xe2e;
		aD.serialNum = (unsigned int)getpid();
		aD.terminationHandler = ^(id aA, CGVirtualDisplay *aB) {
			exit(0);
		};
		CGVirtualDisplay *aV = [[CGVirtualDisplay alloc] initWithDescriptor:aD];
		if(aV == nil) {
			fprintf(stderr, "virtual_display: the display could not be made\n");
			return 1;
		}
		// 1 point = 1 pixel, as the virtual X display of Linux
		CGVirtualDisplaySettings *aS = [[CGVirtualDisplaySettings alloc] init];
		aS.hiDPI = 0;
		aS.modes = @[[[CGVirtualDisplayMode alloc] initWithWidth:aW height:aH refreshRate:60]];
		if(![aV applySettings:aS]) {
			fprintf(stderr, "virtual_display: its mode could not be set\n");
			return 1;
		}
		CGDirectDisplayID aId = aV.displayID;
		CGRect aR = CGRectZero;
		for(int i = 0;i < 100;i++) {
			aR = CGDisplayBounds(aId);
			if(aR.size.width == aW && aR.size.height == aH) {
				break;
			}
			[[NSRunLoop currentRunLoop] runUntilDate:[NSDate dateWithTimeIntervalSinceNow:0.1]];
		}
		printf("SCREEN %u %d %d %d %d\n", aId, (int)aR.origin.x, (int)aR.origin.y, (int)aR.size.width, (int)aR.size.height);
		fflush(stdout);
		signal(SIGTERM, quit);
		signal(SIGINT, quit);
		signal(SIGHUP, quit);
		// Kept alive (the display lives as long as its object)
		while(true) {
			[[NSRunLoop currentRunLoop] runUntilDate:[NSDate dateWithTimeIntervalSinceNow:1]];
			(void)aV.displayID;
		}
	}
	return 0;
}
