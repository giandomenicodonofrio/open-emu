#pragma once
#ifdef __ANDROID__
#define VK_USE_PLATFORM_ANDROID_KHR
#define VK_NO_PROTOTYPES
#include "libretro/openemu_vulkan_abi.h"
#include <android/native_window.h>
#include <dlfcn.h>
#include <mutex>
#include <atomic>
#include <vector>
#include <cstring>
#include <algorithm>
#include <cstdio>
#include "vulkan_probe_geometry.h"
#include "psp_vk_policy.h"

// Experimental synchronous frontend for PPSSPP's v1/v5 Vulkan ABI.
// Core owns its virtual swapchain; frontend owns the actual Android swapchain,
// instance, device and transfer resources. No CPU pixel readback.
namespace oe_vk {
struct Session {
    ANativeWindow *window=nullptr;
    void *loader=nullptr;
    VkInstance instance=VK_NULL_HANDLE;
    VkSurfaceKHR surface=VK_NULL_HANDLE;
    VkPhysicalDevice gpu=VK_NULL_HANDLE;
    VkDevice device=VK_NULL_HANDLE;
    VkQueue queue=VK_NULL_HANDLE;
    uint32_t family=0;
    VkSwapchainKHR swap=VK_NULL_HANDLE;
    VkExtent2D extent{};
    VkFormat format=VK_FORMAT_UNDEFINED;
    std::vector<VkImage> images;
    VkCommandPool pool=VK_NULL_HANDLE;
    VkCommandBuffer cmd=VK_NULL_HANDLE;
    VkSemaphore acquired=VK_NULL_HANDLE,rendered=VK_NULL_HANDLE;
    VkFence fence=VK_NULL_HANDLE;
    retro_hw_render_callback hw{};
    retro_hw_render_context_negotiation_interface_vulkan negotiation{};
    retro_hw_render_interface_vulkan iface{};
    std::mutex queue_lock,image_lock;
    retro_vulkan_image image{};
    std::vector<VkSemaphore> waits;
    VkSemaphore signal=VK_NULL_HANDLE;
    bool new_image=false,hw_ok=false,negotiated=false;
    std::atomic<bool> failed{false};
    std::atomic<unsigned> sync{0};
    const char *error="none";
#define FN(n) PFN_##n n=nullptr
    FN(vkGetInstanceProcAddr);FN(vkGetDeviceProcAddr);FN(vkCreateInstance);FN(vkDestroyInstance);
    FN(vkEnumerateInstanceExtensionProperties);FN(vkEnumeratePhysicalDevices);
    FN(vkGetPhysicalDeviceQueueFamilyProperties);FN(vkGetPhysicalDeviceSurfaceSupportKHR);
    FN(vkEnumerateDeviceExtensionProperties);FN(vkGetPhysicalDeviceFormatProperties);
    FN(vkCreateAndroidSurfaceKHR);FN(vkDestroySurfaceKHR);FN(vkGetPhysicalDeviceSurfaceCapabilitiesKHR);
    FN(vkGetPhysicalDeviceSurfaceFormatsKHR);FN(vkDestroyDevice);FN(vkDeviceWaitIdle);FN(vkQueueWaitIdle);
    FN(vkCreateSwapchainKHR);FN(vkDestroySwapchainKHR);FN(vkGetSwapchainImagesKHR);
    FN(vkAcquireNextImageKHR);FN(vkQueuePresentKHR);FN(vkCreateCommandPool);FN(vkDestroyCommandPool);
    FN(vkAllocateCommandBuffers);FN(vkResetCommandBuffer);FN(vkBeginCommandBuffer);FN(vkEndCommandBuffer);
    FN(vkCmdPipelineBarrier);FN(vkCmdBlitImage);FN(vkQueueSubmit);
    FN(vkCreateSemaphore);FN(vkDestroySemaphore);FN(vkCreateFence);FN(vkDestroyFence);FN(vkWaitForFences);FN(vkResetFences);
#undef FN
    bool fail(const char *where,VkResult result=VK_ERROR_INITIALIZATION_FAILED){
        error=where;failed=true;fprintf(stderr,"OpenEmu Vulkan: %s (%d)\n",where,static_cast<int>(result));return false;
    }
    template<class P> bool inst(P &p,const char *name){p=reinterpret_cast<P>(vkGetInstanceProcAddr(instance,name));return p!=nullptr;}
    template<class P> bool dev(P &p,const char *name){p=reinterpret_cast<P>(vkGetDeviceProcAddr(device,name));return p!=nullptr;}
    static bool has(const std::vector<VkExtensionProperties>& list,const char *name){
        for(const auto &p:list)if(!strcmp(p.extensionName,name))return true;
        return false;
    }
#define INST(n) if(!inst(n,#n))return fail(#n)
#define DEV(n) if(!dev(n,#n))return fail(#n)
#define CHECK(e) do{VkResult res_=(e);if(res_!=VK_SUCCESS)return fail(#e,res_);}while(0)
    // Takes one acquired reference; call before the core is loaded.
    bool begin(ANativeWindow *w){
        window=w;
        if(!window)return fail("No Android surface");
        loader=dlopen("libvulkan.so",RTLD_NOW|RTLD_LOCAL);
        if(!loader)return fail("Vulkan loader unavailable");
        vkGetInstanceProcAddr=reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(loader,"vkGetInstanceProcAddr"));
        if(!vkGetInstanceProcAddr)return fail("Vulkan loader symbols");
        INST(vkCreateInstance);INST(vkEnumerateInstanceExtensionProperties);
        uint32_t n=0;CHECK(vkEnumerateInstanceExtensionProperties(nullptr,&n,nullptr));
        if(!n||n>4096)return fail("Instance extensions");
        std::vector<VkExtensionProperties> exts(n);CHECK(vkEnumerateInstanceExtensionProperties(nullptr,&n,exts.data()));exts.resize(n);
        std::vector<const char*> enabled={VK_KHR_SURFACE_EXTENSION_NAME,VK_KHR_ANDROID_SURFACE_EXTENSION_NAME};
        for(auto name:enabled)if(!has(exts,name))return fail(name);
        for(auto name:{"VK_KHR_get_physical_device_properties2","VK_EXT_swapchain_colorspace"})if(has(exts,name))enabled.push_back(name);
        uint32_t api=VK_API_VERSION_1_0;
        auto version=reinterpret_cast<PFN_vkEnumerateInstanceVersion>(vkGetInstanceProcAddr(nullptr,"vkEnumerateInstanceVersion"));
        if(version&&version(&api)!=VK_SUCCESS)api=VK_API_VERSION_1_0;
        api=std::min(api&0xfffff000u,VK_MAKE_VERSION(1,4,0));
        VkApplicationInfo app{};app.sType=VK_STRUCTURE_TYPE_APPLICATION_INFO;app.pApplicationName="Open Emu PSP";app.apiVersion=api;
        VkInstanceCreateInfo ci{};ci.sType=VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;ci.pApplicationInfo=&app;ci.enabledExtensionCount=static_cast<uint32_t>(enabled.size());ci.ppEnabledExtensionNames=enabled.data();
        CHECK(vkCreateInstance(&ci,nullptr,&instance));
        INST(vkDestroyInstance);INST(vkGetDeviceProcAddr);INST(vkCreateAndroidSurfaceKHR);INST(vkDestroySurfaceKHR);
        INST(vkEnumeratePhysicalDevices);INST(vkGetPhysicalDeviceQueueFamilyProperties);INST(vkGetPhysicalDeviceSurfaceSupportKHR);
        INST(vkEnumerateDeviceExtensionProperties);INST(vkGetPhysicalDeviceFormatProperties);
        INST(vkGetPhysicalDeviceSurfaceCapabilitiesKHR);INST(vkGetPhysicalDeviceSurfaceFormatsKHR);
        VkAndroidSurfaceCreateInfoKHR sci{};sci.sType=VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR;sci.window=window;
        CHECK(vkCreateAndroidSurfaceKHR(instance,&sci,nullptr,&surface));
        CHECK(vkEnumeratePhysicalDevices(instance,&n,nullptr));
        if(!n||n>64)return fail("No physical device");
        std::vector<VkPhysicalDevice> devices(n);CHECK(vkEnumeratePhysicalDevices(instance,&n,devices.data()));devices.resize(n);
        // PPSSPP 1.19.3 creates its device using the FIRST graphics family.
        // Require that same family to support compute and Android presentation.
        for(auto candidate:devices){
            uint32_t count=0;if(vkEnumerateDeviceExtensionProperties(candidate,nullptr,&count,nullptr)!=VK_SUCCESS||count>4096)continue;
            std::vector<VkExtensionProperties> de(count);
            if(vkEnumerateDeviceExtensionProperties(candidate,nullptr,&count,de.data())!=VK_SUCCESS)continue;
            de.resize(count);if(!has(de,VK_KHR_SWAPCHAIN_EXTENSION_NAME))continue;
            vkGetPhysicalDeviceQueueFamilyProperties(candidate,&count,nullptr);
            if(!count||count>256)continue;
            std::vector<VkQueueFamilyProperties> families(count);
            vkGetPhysicalDeviceQueueFamilyProperties(candidate,&count,families.data());
            for(uint32_t i=0;i<count;i++){
                if(!(families[i].queueFlags&VK_QUEUE_GRAPHICS_BIT))continue;
                VkBool32 present=VK_FALSE;
                if(families[i].queueCount&&(families[i].queueFlags&VK_QUEUE_COMPUTE_BIT)&&
                   vkGetPhysicalDeviceSurfaceSupportKHR(candidate,i,surface,&present)==VK_SUCCESS&&present){gpu=candidate;family=i;}
                break;
            }
            if(gpu)break;
        }
        if(!gpu)return fail("No compatible graphics/compute/present queue");
        VkSurfaceCapabilitiesKHR caps{};CHECK(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(gpu,surface,&caps));
        if(!(caps.supportedUsageFlags&VK_IMAGE_USAGE_TRANSFER_DST_BIT))return fail("Swapchain transfer destination unsupported");
        return true;
    }
    static uintptr_t framebuffer(){return 0;}
    static Session *self;
    static retro_proc_address_t proc(const char *name){
        return self&&self->vkGetInstanceProcAddr?reinterpret_cast<retro_proc_address_t>(self->vkGetInstanceProcAddr(self->instance,name)):nullptr;
    }
    bool accept_hw(void *data){
        if(!data||!surface)return false;
        auto *cb=static_cast<retro_hw_render_callback*>(data);
        if(cb->context_type!=RETRO_HW_CONTEXT_VULKAN||!cb->context_reset)return false;
        cb->get_current_framebuffer=framebuffer;cb->get_proc_address=proc;hw=*cb;hw_ok=true;return true;
    }
    bool accept_negotiation(void *data){
        if(!data||!hw_ok)return false;
        auto *n=static_cast<retro_hw_render_context_negotiation_interface_vulkan*>(data);
        if(n->interface_type!=RETRO_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE_VULKAN||
           n->interface_version!=RETRO_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE_VULKAN_VERSION||!n->create_device)return false;
        negotiation=*n;negotiated=true;return true;
    }
    static void set_image(void *p,const retro_vulkan_image *img,uint32_t count,const VkSemaphore *sems,uint32_t source){
        auto &s=*static_cast<Session*>(p);std::lock_guard<std::mutex> l(s.image_lock);
        if(!img||!img->create_info.image||count>16||(count&&!sems)||!oe_vk_policy::same_family(source,s.family)){
            s.fail("Unsupported image or queue ownership");return;
        }
        s.image=*img;s.waits.clear();if(count)s.waits.assign(sems,sems+count);s.new_image=true;
    }
    static uint32_t get_index(void *p){return static_cast<Session*>(p)->sync.load();}
    static uint32_t get_mask(void *){return oe_vk_policy::sync_mask;}
    static void set_commands(void *p,uint32_t count,const VkCommandBuffer *){
        // Pinned PPSSPP submits its own commands (verified upstream path).
        if(count)static_cast<Session*>(p)->fail("Deferred command buffers unsupported");
    }
    static void wait_index(void *p){
        auto &s=*static_cast<Session*>(p);std::lock_guard<std::mutex> l(s.queue_lock);
        if(s.queue&&s.vkQueueWaitIdle&&s.vkQueueWaitIdle(s.queue)!=VK_SUCCESS)s.fail("Core queue wait");
    }
    static void lock_queue(void *p){static_cast<Session*>(p)->queue_lock.lock();}
    static void unlock_queue(void *p){static_cast<Session*>(p)->queue_lock.unlock();}
    static void set_signal(void *p,VkSemaphore semaphore){
        auto &s=*static_cast<Session*>(p);std::lock_guard<std::mutex> l(s.image_lock);s.signal=semaphore;
    }
    bool initialize(){
        if(!hw_ok||!negotiated)return fail("Missing Vulkan v1 negotiation");
        retro_vulkan_context c{};
        const char *extensions[]={VK_KHR_SWAPCHAIN_EXTENSION_NAME};
        VkPhysicalDeviceFeatures features{};
        if(!negotiation.create_device(&c,instance,gpu,surface,vkGetInstanceProcAddr,extensions,1,nullptr,0,&features))
            return fail("PPSSPP create_device failed");
        device=c.device;queue=c.queue;
        if(!device||!queue||c.gpu!=gpu||c.queue_family_index!=family||c.presentation_queue!=queue||
           c.presentation_queue_family_index!=family)return fail("Negotiated Vulkan queue mismatch");
        DEV(vkDestroyDevice);DEV(vkDeviceWaitIdle);DEV(vkQueueWaitIdle);
        DEV(vkCreateSwapchainKHR);DEV(vkDestroySwapchainKHR);DEV(vkGetSwapchainImagesKHR);
        DEV(vkAcquireNextImageKHR);DEV(vkQueuePresentKHR);DEV(vkCreateCommandPool);DEV(vkDestroyCommandPool);
        DEV(vkAllocateCommandBuffers);DEV(vkResetCommandBuffer);DEV(vkBeginCommandBuffer);DEV(vkEndCommandBuffer);
        DEV(vkCmdPipelineBarrier);DEV(vkCmdBlitImage);DEV(vkQueueSubmit);
        DEV(vkCreateSemaphore);DEV(vkDestroySemaphore);DEV(vkCreateFence);DEV(vkDestroyFence);DEV(vkWaitForFences);DEV(vkResetFences);
        // Set the interface before core ContextReset, which creates its own
        // virtual swapchain and installs these callbacks.
        iface.interface_type=RETRO_HW_RENDER_INTERFACE_VULKAN;iface.interface_version=RETRO_HW_RENDER_INTERFACE_VULKAN_VERSION;
        iface.handle=this;iface.instance=instance;iface.gpu=gpu;iface.device=device;iface.get_device_proc_addr=vkGetDeviceProcAddr;
        iface.get_instance_proc_addr=vkGetInstanceProcAddr;iface.queue=queue;iface.queue_index=family;
        iface.set_image=set_image;iface.get_sync_index=get_index;iface.get_sync_index_mask=get_mask;
        iface.set_command_buffers=set_commands;iface.wait_sync_index=wait_index;iface.lock_queue=lock_queue;iface.unlock_queue=unlock_queue;iface.set_signal_semaphore=set_signal;
        VkSurfaceCapabilitiesKHR caps{};CHECK(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(gpu,surface,&caps));
        if(!(caps.supportedUsageFlags&VK_IMAGE_USAGE_TRANSFER_DST_BIT)||!caps.supportedCompositeAlpha)return fail("Swapchain capabilities");
        uint32_t count=0;CHECK(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu,surface,&count,nullptr));
        if(!count||count>256)return fail("Surface formats");
        std::vector<VkSurfaceFormatKHR> formats(count);CHECK(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu,surface,&count,formats.data()));formats.resize(count);
        VkSurfaceFormatKHR chosen{};
        for(auto x:formats){
            if(x.format==VK_FORMAT_UNDEFINED)x.format=VK_FORMAT_R8G8B8A8_UNORM;
            if(x.format!=VK_FORMAT_R8G8B8A8_UNORM&&x.format!=VK_FORMAT_B8G8R8A8_UNORM&&x.format!=VK_FORMAT_R8G8B8A8_SRGB&&x.format!=VK_FORMAT_B8G8R8A8_SRGB)continue;
            VkFormatProperties props{};vkGetPhysicalDeviceFormatProperties(gpu,x.format,&props);
            if(props.optimalTilingFeatures&VK_FORMAT_FEATURE_BLIT_DST_BIT){chosen=x;format=x.format;break;}
        }
        if(format==VK_FORMAT_UNDEFINED)return fail("No blit-capable RGBA swapchain");
        extent=caps.currentExtent;
        if(extent.width==UINT32_MAX){extent.width=oe_vk_probe::clamp(480,caps.minImageExtent.width,caps.maxImageExtent.width);extent.height=oe_vk_probe::clamp(272,caps.minImageExtent.height,caps.maxImageExtent.height);}
        if(!extent.width||!extent.height||extent.width>8192||extent.height>8192)return fail("Surface extent");
        VkSwapchainCreateInfoKHR sc{};sc.sType=VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;sc.surface=surface;
        sc.minImageCount=oe_vk_probe::image_count(caps.minImageCount,caps.maxImageCount);
        if(sc.minImageCount>16)return fail("Swapchain image count");
        sc.imageFormat=format;sc.imageColorSpace=chosen.colorSpace;sc.imageExtent=extent;sc.imageArrayLayers=1;
        sc.imageUsage=VK_IMAGE_USAGE_TRANSFER_DST_BIT;sc.imageSharingMode=VK_SHARING_MODE_EXCLUSIVE;
        sc.preTransform=caps.currentTransform;sc.compositeAlpha=static_cast<VkCompositeAlphaFlagBitsKHR>(oe_vk_probe::lowest_bit(caps.supportedCompositeAlpha));
        sc.presentMode=VK_PRESENT_MODE_FIFO_KHR;sc.clipped=VK_TRUE;
        CHECK(vkCreateSwapchainKHR(device,&sc,nullptr,&swap));CHECK(vkGetSwapchainImagesKHR(device,swap,&count,nullptr));
        if(!count||count>32)return fail("Swapchain images");
        images.resize(count);CHECK(vkGetSwapchainImagesKHR(device,swap,&count,images.data()));images.resize(count);
        VkCommandPoolCreateInfo pc{};pc.sType=VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;pc.flags=VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;pc.queueFamilyIndex=family;
        CHECK(vkCreateCommandPool(device,&pc,nullptr,&pool));
        VkCommandBufferAllocateInfo ac{};ac.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;ac.commandPool=pool;ac.level=VK_COMMAND_BUFFER_LEVEL_PRIMARY;ac.commandBufferCount=1;
        CHECK(vkAllocateCommandBuffers(device,&ac,&cmd));
        VkSemaphoreCreateInfo si{};si.sType=VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
        CHECK(vkCreateSemaphore(device,&si,nullptr,&acquired));CHECK(vkCreateSemaphore(device,&si,nullptr,&rendered));
        VkFenceCreateInfo fi{};fi.sType=VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;CHECK(vkCreateFence(device,&fi,nullptr,&fence));
        hw.context_reset();
        return !failed;
    }
    bool present(unsigned w,unsigned h){
        if(failed||!swap||w!=480||h!=272)return fail("Invalid Vulkan output geometry");
        retro_vulkan_image src{};std::vector<VkSemaphore> wait;VkSemaphore done=VK_NULL_HANDLE;
        {
            std::lock_guard<std::mutex> l(image_lock);
            if(!new_image)return false;
            src=image;wait.swap(waits);done=signal;signal=VK_NULL_HANDLE;new_image=false;
        }
        // GENERAL must not be transitioned by a libretro frontend; this
        // conservative bridge accepts only the pinned core's shader-read layout.
        if(src.image_layout!=VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL||
           src.create_info.subresourceRange.baseMipLevel!=0||src.create_info.subresourceRange.baseArrayLayer!=0||
           src.create_info.subresourceRange.aspectMask!=VK_IMAGE_ASPECT_COLOR_BIT)return fail("Unsupported core image layout");
        VkFormatProperties props{};vkGetPhysicalDeviceFormatProperties(gpu,src.create_info.format,&props);
        if(!(props.optimalTilingFeatures&VK_FORMAT_FEATURE_BLIT_SRC_BIT))return fail("Core image cannot be blitted");
        uint32_t index=0;
        VkResult acquire=vkAcquireNextImageKHR(device,swap,2000000000ull,acquired,VK_NULL_HANDLE,&index);
        if(acquire!=VK_SUCCESS&&acquire!=VK_SUBOPTIMAL_KHR)return fail("Acquire Android image",acquire);
        if(index>=images.size())return fail("Invalid swapchain index");
        CHECK(vkResetFences(device,1,&fence));CHECK(vkResetCommandBuffer(cmd,0));
        VkCommandBufferBeginInfo begin{};begin.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;begin.flags=VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        CHECK(vkBeginCommandBuffer(cmd,&begin));
        VkImageMemoryBarrier barriers[2]{};
        for(auto &b:barriers){b.sType=VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;b.srcQueueFamilyIndex=b.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;b.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};}
        auto &a=barriers[0];auto &b=barriers[1];
        a.image=src.create_info.image;a.oldLayout=src.image_layout;a.newLayout=VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;a.srcAccessMask=VK_ACCESS_MEMORY_WRITE_BIT|VK_ACCESS_MEMORY_READ_BIT;a.dstAccessMask=VK_ACCESS_TRANSFER_READ_BIT;
        b.image=images[index];b.oldLayout=VK_IMAGE_LAYOUT_UNDEFINED;b.newLayout=VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;b.dstAccessMask=VK_ACCESS_TRANSFER_WRITE_BIT;
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,VK_PIPELINE_STAGE_TRANSFER_BIT,0,0,nullptr,0,nullptr,2,barriers);
        VkImageBlit blit{};blit.srcSubresource={VK_IMAGE_ASPECT_COLOR_BIT,0,0,1};blit.dstSubresource=blit.srcSubresource;
        blit.srcOffsets[0]={0,hw.bottom_left_origin?static_cast<int32_t>(h):0,0};
        blit.srcOffsets[1]={static_cast<int32_t>(w),hw.bottom_left_origin?0:static_cast<int32_t>(h),1};
        blit.dstOffsets[1]={static_cast<int32_t>(extent.width),static_cast<int32_t>(extent.height),1};
        vkCmdBlitImage(cmd,a.image,a.newLayout,b.image,b.newLayout,1,&blit,VK_FILTER_NEAREST);
        a.oldLayout=a.newLayout;a.newLayout=src.image_layout;a.srcAccessMask=VK_ACCESS_TRANSFER_READ_BIT;a.dstAccessMask=VK_ACCESS_MEMORY_READ_BIT|VK_ACCESS_MEMORY_WRITE_BIT;
        b.oldLayout=b.newLayout;b.newLayout=VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;b.srcAccessMask=VK_ACCESS_TRANSFER_WRITE_BIT;b.dstAccessMask=0;
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_TRANSFER_BIT,VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,0,0,nullptr,0,nullptr,2,barriers);
        CHECK(vkEndCommandBuffer(cmd));
        wait.push_back(acquired);std::vector<VkPipelineStageFlags> stages(wait.size(),VK_PIPELINE_STAGE_TRANSFER_BIT);
        VkSemaphore signals[]={rendered,done};
        VkSubmitInfo submit{};submit.sType=VK_STRUCTURE_TYPE_SUBMIT_INFO;submit.waitSemaphoreCount=static_cast<uint32_t>(wait.size());submit.pWaitSemaphores=wait.data();submit.pWaitDstStageMask=stages.data();
        submit.commandBufferCount=1;submit.pCommandBuffers=&cmd;submit.signalSemaphoreCount=done?2:1;submit.pSignalSemaphores=signals;
        {
            std::lock_guard<std::mutex> l(queue_lock);
            CHECK(vkQueueSubmit(queue,1,&submit,fence));
            VkPresentInfoKHR p{};p.sType=VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;p.waitSemaphoreCount=1;p.pWaitSemaphores=&rendered;p.swapchainCount=1;p.pSwapchains=&swap;p.pImageIndices=&index;
            VkResult r=vkQueuePresentKHR(queue,&p);
            if(r!=VK_SUCCESS&&r!=VK_SUBOPTIMAL_KHR)return fail("Present Android image",r);
            CHECK(vkWaitForFences(device,1,&fence,VK_TRUE,2000000000ull));
            // One in-flight transfer; idle also ensures the present wait
            // semaphore can be reused. Optimize only after device validation.
            CHECK(vkQueueWaitIdle(queue));
        }
        sync.store(oe_vk_policy::next_index(sync.load()));return true;
    }
    void close(){
        if(device){
            if(vkDeviceWaitIdle)vkDeviceWaitIdle(device);
            if(fence&&vkDestroyFence)vkDestroyFence(device,fence,nullptr);
            if(rendered&&vkDestroySemaphore)vkDestroySemaphore(device,rendered,nullptr);
            if(acquired&&vkDestroySemaphore)vkDestroySemaphore(device,acquired,nullptr);
            if(pool&&vkDestroyCommandPool)vkDestroyCommandPool(device,pool,nullptr);
            if(swap&&vkDestroySwapchainKHR)vkDestroySwapchainKHR(device,swap,nullptr);
            if(negotiated&&negotiation.destroy_device)negotiation.destroy_device();
            if(vkDestroyDevice)vkDestroyDevice(device,nullptr);
        }
        if(surface&&vkDestroySurfaceKHR)vkDestroySurfaceKHR(instance,surface,nullptr);
        if(instance&&vkDestroyInstance)vkDestroyInstance(instance,nullptr);
        if(loader)dlclose(loader);
        if(window)ANativeWindow_release(window);
    }
#undef INST
#undef DEV
#undef CHECK
};
Session *Session::self=nullptr;
static Session *session=nullptr;
static ANativeWindow *pending=nullptr;
static void set_window(ANativeWindow *w){
    if(pending)ANativeWindow_release(pending);
    pending=w;
}
static void close(){
    if(session){session->close();delete session;session=nullptr;Session::self=nullptr;}
    if(pending){ANativeWindow_release(pending);pending=nullptr;}
}
static bool begin(){
    auto *w=pending;pending=nullptr;
    if(session){session->close();delete session;}
    session=new Session;Session::self=session;
    if(session->begin(w))return true;
    close();return false;
}
}
#endif
