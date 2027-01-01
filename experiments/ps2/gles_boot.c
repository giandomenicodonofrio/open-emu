#ifdef __ANDROID__
#include "gles_boot.h"
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <dlfcn.h>
#include <stdio.h>
#include <string.h>

#define SIDE 2048
static EGLDisplay display = EGL_NO_DISPLAY;
static EGLContext context = EGL_NO_CONTEXT;
static EGLSurface surface = EGL_NO_SURFACE;
static struct retro_hw_render_callback hw;
static bool accepted, reset, failed;
static unsigned frames;
static GLint major, minor;
static bool onscreen,play_depth;
static GLuint target, color, depth;

static uintptr_t framebuffer(void) { return target; }
static retro_proc_address_t proc(const char *name) {
    retro_proc_address_t p = (retro_proc_address_t)eglGetProcAddress(name);
    return p ? p : (retro_proc_address_t)dlsym(RTLD_DEFAULT, name);
}
void oe_ps2_gl_close(void) {
    if (display != EGL_NO_DISPLAY) {
        if(context!=EGL_NO_CONTEXT && eglGetCurrentContext()==context) {
            if(target) glDeleteFramebuffers(1,&target);
            if(color) glDeleteTextures(1,&color);
            if(depth) glDeleteRenderbuffers(1,&depth);
        }
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context);
        if (surface != EGL_NO_SURFACE) eglDestroySurface(display, surface);
        eglTerminate(display);
    }
    eglReleaseThread();
    display=EGL_NO_DISPLAY; context=EGL_NO_CONTEXT; surface=EGL_NO_SURFACE;
    accepted=false; reset=false; failed=false; frames=0; major=minor=0;
    target=color=depth=0; onscreen=play_depth=false;
    memset(&hw, 0, sizeof(hw));
}
static bool open_context(ANativeWindow *window,bool play,char *error,size_t size) {
    oe_ps2_gl_close();
    play_depth=play;
    onscreen=window!=NULL;
    const EGLint config_attrs[] = { EGL_SURFACE_TYPE,onscreen?EGL_WINDOW_BIT:EGL_PBUFFER_BIT,
        EGL_RENDERABLE_TYPE,EGL_OPENGL_ES3_BIT_KHR, EGL_RED_SIZE,8,
        EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE };
    const EGLint surface_attrs[] = { EGL_WIDTH,1,EGL_HEIGHT,1,EGL_NONE };
    EGLConfig cfg; EGLint count=0;
    display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if(display==EGL_NO_DISPLAY||!eglInitialize(display,NULL,NULL)||
       !eglBindAPI(EGL_OPENGL_ES_API)||
       !eglChooseConfig(display,config_attrs,&cfg,1,&count)||count<1) goto fail;
    if(onscreen) {
        EGLint visual;
        if(!eglGetConfigAttrib(display,cfg,EGL_NATIVE_VISUAL_ID,&visual)||
           ANativeWindow_setBuffersGeometry(window,0,0,visual)!=0) goto fail;
        surface=eglCreateWindowSurface(display,cfg,window,NULL);
    } else surface=eglCreatePbufferSurface(display,cfg,surface_attrs);
    if(surface==EGL_NO_SURFACE) goto fail;
    /* Prefer ES 3.2, then 3.1. Reject ES 3.0: the upstream GS needs compute. */
    for(EGLint v=2;v>=1;--v) {
        const EGLint attrs[]={EGL_CONTEXT_MAJOR_VERSION_KHR,3,EGL_CONTEXT_MINOR_VERSION_KHR,v,EGL_NONE};
        context=eglCreateContext(display,cfg,EGL_NO_CONTEXT,attrs);
        if(context!=EGL_NO_CONTEXT) break;
    }
    if(context==EGL_NO_CONTEXT) {
        const EGLint attrs[]={EGL_CONTEXT_CLIENT_VERSION,3,EGL_NONE};
        context=eglCreateContext(display,cfg,EGL_NO_CONTEXT,attrs);
    }
    if(context==EGL_NO_CONTEXT||!eglMakeCurrent(display,surface,surface,context)) goto fail;
    glGetIntegerv(GL_MAJOR_VERSION,&major); glGetIntegerv(GL_MINOR_VERSION,&minor);
    if(major<3||(major==3&&minor<(play?2:1))) {
        snprintf(error,size,"OpenGL ES 3.%d+ required; found %d.%d",play?2:1,major,minor);
        oe_ps2_gl_close(); return false;
    }
    glGenTextures(1,&color);
    glBindTexture(GL_TEXTURE_2D,color);
    glTexStorage2D(GL_TEXTURE_2D,1,GL_RGBA8,SIDE,SIDE);
    glGenFramebuffers(1,&target);
    glBindFramebuffer(GL_FRAMEBUFFER,target);
    glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,color,0);
    if(play_depth){
        glGenRenderbuffers(1,&depth);glBindRenderbuffer(GL_RENDERBUFFER,depth);
        glRenderbufferStorage(GL_RENDERBUFFER,GL_DEPTH_COMPONENT24,SIDE,SIDE);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_RENDERBUFFER,depth);
        glBindRenderbuffer(GL_RENDERBUFFER,0);
    }
    if(!target||!color||(play_depth&&!depth)||glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE||
       glGetError()!=GL_NO_ERROR) {
        snprintf(error,size,"Cannot allocate GLES frame target");
        oe_ps2_gl_close(); return false;
    }
    if(onscreen) eglSwapInterval(display,1);
    return true;
fail:
    snprintf(error,size,"EGL initialization failed (0x%x)",(unsigned)eglGetError());
    oe_ps2_gl_close(); return false;
}
bool oe_ps2_gl_open(ANativeWindow *window,char *error,size_t size) {
    return open_context(window,false,error,size);
}
bool oe_ps2_gl_open_play(ANativeWindow *window,char *error,size_t size) {
    return open_context(window,true,error,size);
}
bool oe_ps2_gl_negotiate(struct retro_hw_render_callback *r) {
    if(!r||context==EGL_NO_CONTEXT||accepted||!r->context_reset||!r->context_destroy||r->stencil) return false;
    if(play_depth){
        if(r->context_type!=RETRO_HW_CONTEXT_OPENGLES3||r->version_major!=3||
           r->version_minor!=2||!r->depth||major<3||(major==3&&minor<2))return false;
    }else if(r->context_type!=RETRO_HW_CONTEXT_OPENGLES_VERSION||r->version_major!=3||
        r->version_minor<1||major<3||(major==3&&(unsigned)minor<r->version_minor)||r->depth)return false;
    r->get_current_framebuffer=framebuffer;
    r->get_proc_address=proc;
    hw=*r; accepted=true; return true;
}
bool oe_ps2_gl_accepted(void) { return accepted; }
void oe_ps2_gl_reset(void) { if(accepted&&!reset){hw.context_reset();reset=true;} }
void oe_ps2_gl_destroy(void) { if(reset){hw.context_destroy();reset=false;} }
void oe_ps2_gl_video(const void *data,unsigned w,unsigned h) {
    if(data!=RETRO_HW_FRAME_BUFFER_VALID) return;
    if(!w||!h||w>SIDE||h>SIDE){failed=true;return;}
    glBindFramebuffer(GL_READ_FRAMEBUFFER,target);
    glReadBuffer(GL_COLOR_ATTACHMENT0);
    if(onscreen) {
        EGLint sw=0,sh=0;
        if(!eglQuerySurface(display,surface,EGL_WIDTH,&sw)||
           !eglQuerySurface(display,surface,EGL_HEIGHT,&sh)||sw<=0||sh<=0) {
            failed=true;return;
        }
        /* Fit the picture inside its own SurfaceView, never resize controls. */
        int dw=sw,dh=(int)((long long)sw*h/w);
        if(dh>sh){dh=sh;dw=(int)((long long)sh*w/h);}
        int x=(sw-dw)/2,y=(sh-dh)/2;
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER,0);
        glDisable(GL_SCISSOR_TEST);glColorMask(GL_TRUE,GL_TRUE,GL_TRUE,GL_TRUE);
        glClearColor(0,0,0,1);glClear(GL_COLOR_BUFFER_BIT);
        glBlitFramebuffer(0,0,(GLint)w,(GLint)h,x,y,x+dw,y+dh,GL_COLOR_BUFFER_BIT,GL_LINEAR);
        if(glGetError()!=GL_NO_ERROR||!eglSwapBuffers(display,surface)){failed=true;return;}
    } else {
        /* A real read forces completion of the core's shared-context blit. */
        unsigned char rgba[4];
        glReadPixels((GLint)(w/2),(GLint)(h/2),1,1,GL_RGBA,GL_UNSIGNED_BYTE,rgba);
        if(glGetError()!=GL_NO_ERROR){failed=true;return;}
    }
    glBindFramebuffer(GL_FRAMEBUFFER,target);
    ++frames;
}
unsigned oe_ps2_gl_frames(void){return frames;}
bool oe_ps2_gl_failed(void){return failed;}
#endif
