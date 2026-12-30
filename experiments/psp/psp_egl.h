#pragma once
// Android-only offscreen GLES3 frontend. Keep EGL current on the retro_run thread.
#ifdef __ANDROID__
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <dlfcn.h>
#include <android/native_window.h>
#include "psp_present_geometry.h"
#include "psp_resolution.h"
#include "libretro/libretro.h"

namespace oe_gl {
static EGLDisplay display=EGL_NO_DISPLAY;
static EGLContext context=EGL_NO_CONTEXT;
static EGLSurface surface=EGL_NO_SURFACE,window_surface=EGL_NO_SURFACE;
static EGLConfig config=nullptr;
static ANativeWindow *window=nullptr;
static bool window_capable=false,context_lost=false;
static GLuint fbo=0,texture=0,depth=0,read_fbo=0,read_texture=0;
static unsigned width=0,height=0;
static retro_hw_render_callback hw{};
static bool accepted=false;
static void drop_window(){
    if(window_surface!=EGL_NO_SURFACE&&display!=EGL_NO_DISPLAY){
        eglDestroySurface(display,window_surface);window_surface=EGL_NO_SURFACE;
    }
    if(window){ANativeWindow_release(window);window=nullptr;}
}
// Takes ownership of an acquired native-window reference. Called on owner thread.
static void set_window(ANativeWindow *next){
    drop_window();
    if(next&&window_capable&&!context_lost)window=next;
    else if(next)ANativeWindow_release(next);
}
static void close(){
    drop_window();
    if(display!=EGL_NO_DISPLAY){
        if(context!=EGL_NO_CONTEXT&&eglGetCurrentContext()==context){
            if(read_fbo)glDeleteFramebuffers(1,&read_fbo);
            if(read_texture)glDeleteTextures(1,&read_texture);
            if(fbo)glDeleteFramebuffers(1,&fbo);
            if(texture)glDeleteTextures(1,&texture);
            if(depth)glDeleteRenderbuffers(1,&depth);
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
        }
        if(surface!=EGL_NO_SURFACE)eglDestroySurface(display,surface);
        if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
        eglTerminate(display);
        eglReleaseThread();
    }
    display=EGL_NO_DISPLAY;context=EGL_NO_CONTEXT;surface=EGL_NO_SURFACE;
    fbo=texture=depth=read_fbo=read_texture=0;hw={};accepted=false;width=height=0;config=nullptr;window_capable=context_lost=false;
}
static bool open(unsigned w,unsigned h){
    close();
    display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if(display==EGL_NO_DISPLAY||!eglInitialize(display,nullptr,nullptr)){close();return false;}
    if(!eglBindAPI(EGL_OPENGL_ES_API)){close();return false;}
    EGLint attrs[]={EGL_SURFACE_TYPE,EGL_PBUFFER_BIT|EGL_WINDOW_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES3_BIT_KHR,
        EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
    EGLConfig cfg=nullptr;EGLint count=0;
    window_capable=eglChooseConfig(display,attrs,&cfg,1,&count)&&count>0;
    if(!window_capable){
        attrs[1]=EGL_PBUFFER_BIT;count=0;
        if(!eglChooseConfig(display,attrs,&cfg,1,&count)||count<1){close();return false;}
    }
    config=cfg;
    const EGLint ca[]={EGL_CONTEXT_CLIENT_VERSION,3,EGL_NONE};
    const EGLint pa[]={EGL_WIDTH,480,EGL_HEIGHT,272,EGL_NONE};
    context=eglCreateContext(display,cfg,EGL_NO_CONTEXT,ca);
    surface=eglCreatePbufferSurface(display,cfg,pa);
    if(context==EGL_NO_CONTEXT||surface==EGL_NO_SURFACE||!eglMakeCurrent(display,surface,surface,context)){close();return false;}
    GLint max_texture=0,max_renderbuffer=0;
    glGetIntegerv(GL_MAX_TEXTURE_SIZE,&max_texture);
    glGetIntegerv(GL_MAX_RENDERBUFFER_SIZE,&max_renderbuffer);
    if(max_texture<=0||max_renderbuffer<=0||w>static_cast<unsigned>(max_texture)||h>static_cast<unsigned>(max_texture)||
       w>static_cast<unsigned>(max_renderbuffer)||h>static_cast<unsigned>(max_renderbuffer)){close();return false;}
    glGenTextures(1,&texture);glBindTexture(GL_TEXTURE_2D,texture);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,nullptr);
    glGenRenderbuffers(1,&depth);glBindRenderbuffer(GL_RENDERBUFFER,depth);
    glRenderbufferStorage(GL_RENDERBUFFER,GL_DEPTH24_STENCIL8,w,h);
    glGenFramebuffers(1,&fbo);glBindFramebuffer(GL_FRAMEBUFFER,fbo);
    glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,texture,0);
    glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_DEPTH_STENCIL_ATTACHMENT,GL_RENDERBUFFER,depth);
    if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE||glGetError()!=GL_NO_ERROR){close();return false;}
    glViewport(0,0,w,h);glClearColor(0,0,0,1);glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT|GL_STENCIL_BUFFER_BIT);
    if(w!=oe_resolution::W||h!=oe_resolution::H){
        // Fixed-size compatibility output: downscale on GPU, not via a full-resolution CPU copy.
        glGenTextures(1,&read_texture);glBindTexture(GL_TEXTURE_2D,read_texture);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,oe_resolution::W,oe_resolution::H,0,GL_RGBA,GL_UNSIGNED_BYTE,nullptr);
        glGenFramebuffers(1,&read_fbo);glBindFramebuffer(GL_FRAMEBUFFER,read_fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,read_texture,0);
        if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE||glGetError()!=GL_NO_ERROR){close();return false;}
    }
    glBindFramebuffer(GL_FRAMEBUFFER,0);glBindTexture(GL_TEXTURE_2D,0);glBindRenderbuffer(GL_RENDERBUFFER,0);
    width=w;height=h;return true;
}
static uintptr_t framebuffer(){return fbo;}
static retro_proc_address_t proc(const char *name){
    auto p=eglGetProcAddress(name);
    if(p)return reinterpret_cast<retro_proc_address_t>(p);
    return reinterpret_cast<retro_proc_address_t>(dlsym(RTLD_DEFAULT,name));
}
static bool negotiate(void *data){
    if(!data||!fbo)return false;
    auto *cb=static_cast<retro_hw_render_callback*>(data);
    if(cb->context_type!=RETRO_HW_CONTEXT_OPENGLES2&&cb->context_type!=RETRO_HW_CONTEXT_OPENGLES3&&
       !(cb->context_type==RETRO_HW_CONTEXT_OPENGLES_VERSION&&cb->version_major<=3))return false;
    if(!cb->context_reset)return false;
    cb->get_current_framebuffer=framebuffer;cb->get_proc_address=proc;
    hw=*cb;accepted=true;return true;
}
static bool reset(){if(!accepted||!hw.context_reset)return false;hw.context_reset();return true;}
// GPU-only blit, using the same context and texture as the libretro core.
// Restore core state and pbuffer before returning, even on a surface error.
static bool present(unsigned w,unsigned h){
    if(!window||!accepted||context_lost||w!=width||h!=height)return false;
    if(window_surface==EGL_NO_SURFACE){
        EGLint visual=0;
        if(!eglGetConfigAttrib(display,config,EGL_NATIVE_VISUAL_ID,&visual)||
           ANativeWindow_setBuffersGeometry(window,static_cast<int>(w),static_cast<int>(h),visual)!=0){
            drop_window();return false;
        }
        window_surface=eglCreateWindowSurface(display,config,window,nullptr);
        if(window_surface==EGL_NO_SURFACE){drop_window();return false;}
    }
    GLint old_read=0,old_draw=0;
    glGetIntegerv(GL_READ_FRAMEBUFFER_BINDING,&old_read);
    glGetIntegerv(GL_DRAW_FRAMEBUFFER_BINDING,&old_draw);
    GLboolean scissor=glIsEnabled(GL_SCISSOR_TEST);
    if(!eglMakeCurrent(display,window_surface,window_surface,context)){
        if(eglGetError()==EGL_CONTEXT_LOST)context_lost=true;
        drop_window();return false;
    }
    eglSwapInterval(display,0);
    EGLint dw=0,dh=0;
    bool ok=eglQuerySurface(display,window_surface,EGL_WIDTH,&dw)&&eglQuerySurface(display,window_surface,EGL_HEIGHT,&dh)&&dw>0&&dh>0;
    if(ok){
        glDisable(GL_SCISSOR_TEST);
        glBindFramebuffer(GL_READ_FRAMEBUFFER,fbo);glBindFramebuffer(GL_DRAW_FRAMEBUFFER,0);
        auto src=oe_present::source(static_cast<int>(w),static_cast<int>(h),hw.bottom_left_origin);
        auto dst=oe_present::target(dw,dh);
        glBlitFramebuffer(src.x0,src.y0,src.x1,src.y1,dst.x0,dst.y0,dst.x1,dst.y1,GL_COLOR_BUFFER_BIT,GL_NEAREST);
        ok=glGetError()==GL_NO_ERROR;
        if(ok&&!eglSwapBuffers(display,window_surface)){
            if(eglGetError()==EGL_CONTEXT_LOST)context_lost=true;
            ok=false;
        }
    }
    if(!eglMakeCurrent(display,surface,surface,context)){
        context_lost=true;return false;
    }
    glBindFramebuffer(GL_READ_FRAMEBUFFER,static_cast<GLuint>(old_read));
    glBindFramebuffer(GL_DRAW_FRAMEBUFFER,static_cast<GLuint>(old_draw));
    if(scissor)glEnable(GL_SCISSOR_TEST);else glDisable(GL_SCISSOR_TEST);
    if(!ok)drop_window();
    return ok;
}
static bool read(uint32_t *dst,unsigned w,unsigned h){
    if(context_lost||!accepted||w!=width||h!=height)return false;
    constexpr unsigned out_w=oe_resolution::W,out_h=oe_resolution::H;
    static uint8_t rgba[out_w*out_h*4];
    GLint fb=0,draw=0,pack=0,align=0,row=0,skip_rows=0,skip_pixels=0;
    GLboolean scissor=glIsEnabled(GL_SCISSOR_TEST);
    glGetIntegerv(GL_DRAW_FRAMEBUFFER_BINDING,&draw);
    glGetIntegerv(GL_READ_FRAMEBUFFER_BINDING,&fb);
    glGetIntegerv(GL_PIXEL_PACK_BUFFER_BINDING,&pack);
    glGetIntegerv(GL_PACK_ALIGNMENT,&align);glGetIntegerv(GL_PACK_ROW_LENGTH,&row);
    glGetIntegerv(GL_PACK_SKIP_ROWS,&skip_rows);glGetIntegerv(GL_PACK_SKIP_PIXELS,&skip_pixels);
    glBindFramebuffer(GL_READ_FRAMEBUFFER,fbo);
    if(read_fbo){
        glDisable(GL_SCISSOR_TEST);glBindFramebuffer(GL_DRAW_FRAMEBUFFER,read_fbo);
        glBlitFramebuffer(0,0,w,h,0,0,out_w,out_h,GL_COLOR_BUFFER_BIT,GL_LINEAR);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER,static_cast<GLuint>(draw));
        if(scissor)glEnable(GL_SCISSOR_TEST);
        glBindFramebuffer(GL_READ_FRAMEBUFFER,read_fbo);
    }
    glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
    glPixelStorei(GL_PACK_ALIGNMENT,1);glPixelStorei(GL_PACK_ROW_LENGTH,0);
    glPixelStorei(GL_PACK_SKIP_ROWS,0);glPixelStorei(GL_PACK_SKIP_PIXELS,0);
    glReadPixels(0,0,out_w,out_h,GL_RGBA,GL_UNSIGNED_BYTE,rgba);
    GLenum result=glGetError();
    glPixelStorei(GL_PACK_ALIGNMENT,align);glPixelStorei(GL_PACK_ROW_LENGTH,row);
    glPixelStorei(GL_PACK_SKIP_ROWS,skip_rows);glPixelStorei(GL_PACK_SKIP_PIXELS,skip_pixels);
    glBindBuffer(GL_PIXEL_PACK_BUFFER,static_cast<GLuint>(pack));glBindFramebuffer(GL_READ_FRAMEBUFFER,static_cast<GLuint>(fb));
    if(result!=GL_NO_ERROR)return false;
    for(unsigned y=0;y<out_h;y++){
        unsigned sy=hw.bottom_left_origin?out_h-1-y:y;
        const uint8_t *src=rgba+static_cast<size_t>(sy)*out_w*4;
        for(unsigned x=0;x<out_w;x++,src+=4)dst[static_cast<size_t>(y)*out_w+x]=0xff000000u|(uint32_t(src[0])<<16)|(uint32_t(src[1])<<8)|src[2];
    }
    return true;
}
}
#endif
