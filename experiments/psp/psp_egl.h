#pragma once
// Android-only offscreen GLES3 frontend. Keep EGL current on the retro_run thread.
#ifdef __ANDROID__
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <dlfcn.h>
#include "libretro/libretro.h"

namespace oe_gl {
static EGLDisplay display=EGL_NO_DISPLAY;
static EGLContext context=EGL_NO_CONTEXT;
static EGLSurface surface=EGL_NO_SURFACE;
static GLuint fbo=0,texture=0,depth=0;
static unsigned width=0,height=0;
static retro_hw_render_callback hw{};
static bool accepted=false;
static void close(){
    if(display!=EGL_NO_DISPLAY){
        if(context!=EGL_NO_CONTEXT&&eglGetCurrentContext()==context){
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
    fbo=texture=depth=0;hw={};accepted=false;width=height=0;
}
static bool open(unsigned w,unsigned h){
    close();
    display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if(display==EGL_NO_DISPLAY||!eglInitialize(display,nullptr,nullptr)){close();return false;}
    if(!eglBindAPI(EGL_OPENGL_ES_API)){close();return false;}
    const EGLint attrs[]={EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES3_BIT_KHR,
        EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
    EGLConfig cfg=nullptr;EGLint count=0;
    if(!eglChooseConfig(display,attrs,&cfg,1,&count)||count<1){close();return false;}
    const EGLint ca[]={EGL_CONTEXT_CLIENT_VERSION,3,EGL_NONE};
    const EGLint pa[]={EGL_WIDTH,static_cast<EGLint>(w),EGL_HEIGHT,static_cast<EGLint>(h),EGL_NONE};
    context=eglCreateContext(display,cfg,EGL_NO_CONTEXT,ca);
    surface=eglCreatePbufferSurface(display,cfg,pa);
    if(context==EGL_NO_CONTEXT||surface==EGL_NO_SURFACE||!eglMakeCurrent(display,surface,surface,context)){close();return false;}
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
static bool read(uint32_t *dst,unsigned w,unsigned h){
    if(!accepted||w!=width||h!=height)return false;
    static uint8_t rgba[480*272*4];
    if(static_cast<size_t>(w)*h*4>sizeof rgba)return false;
    GLint fb=0,pack=0,align=0,row=0,skip_rows=0,skip_pixels=0;
    glGetIntegerv(GL_READ_FRAMEBUFFER_BINDING,&fb);
    glGetIntegerv(GL_PIXEL_PACK_BUFFER_BINDING,&pack);
    glGetIntegerv(GL_PACK_ALIGNMENT,&align);glGetIntegerv(GL_PACK_ROW_LENGTH,&row);
    glGetIntegerv(GL_PACK_SKIP_ROWS,&skip_rows);glGetIntegerv(GL_PACK_SKIP_PIXELS,&skip_pixels);
    glBindFramebuffer(GL_READ_FRAMEBUFFER,fbo);glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
    glPixelStorei(GL_PACK_ALIGNMENT,1);glPixelStorei(GL_PACK_ROW_LENGTH,0);
    glPixelStorei(GL_PACK_SKIP_ROWS,0);glPixelStorei(GL_PACK_SKIP_PIXELS,0);
    glReadPixels(0,0,w,h,GL_RGBA,GL_UNSIGNED_BYTE,rgba);
    GLenum result=glGetError();
    glPixelStorei(GL_PACK_ALIGNMENT,align);glPixelStorei(GL_PACK_ROW_LENGTH,row);
    glPixelStorei(GL_PACK_SKIP_ROWS,skip_rows);glPixelStorei(GL_PACK_SKIP_PIXELS,skip_pixels);
    glBindBuffer(GL_PIXEL_PACK_BUFFER,static_cast<GLuint>(pack));glBindFramebuffer(GL_READ_FRAMEBUFFER,static_cast<GLuint>(fb));
    if(result!=GL_NO_ERROR)return false;
    for(unsigned y=0;y<h;y++){
        unsigned sy=hw.bottom_left_origin?h-1-y:y;
        const uint8_t *src=rgba+static_cast<size_t>(sy)*w*4;
        for(unsigned x=0;x<w;x++,src+=4)dst[static_cast<size_t>(y)*w+x]=0xff000000u|(uint32_t(src[0])<<16)|(uint32_t(src[1])<<8)|src[2];
    }
    return true;
}
}
#endif
