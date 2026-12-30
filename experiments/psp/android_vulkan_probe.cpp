// Explicit diagnostic, not a PPSSPP rendering backend. No Vulkan loader
// dependency at install time (Android API 23 and devices without Vulkan).
#define VK_USE_PLATFORM_ANDROID_KHR
#define VK_NO_PROTOTYPES
#include <vulkan/vulkan.h>
#include <android/native_window_jni.h>
#include <dlfcn.h>
#include <jni.h>
#include <algorithm>
#include <cstring>
#include <string>
#include <vector>
#include <chrono>
#include "vulkan_probe_geometry.h"

namespace {
struct Probe {
    ANativeWindow *window=nullptr;
    void *loader=nullptr;
    VkInstance instance=VK_NULL_HANDLE;
    VkSurfaceKHR surface=VK_NULL_HANDLE;
    VkPhysicalDevice gpu=VK_NULL_HANDLE;
    VkDevice device=VK_NULL_HANDLE;
    VkQueue queue=VK_NULL_HANDLE;
    VkSwapchainKHR swapchain=VK_NULL_HANDLE;
    VkCommandPool pool=VK_NULL_HANDLE;
    VkSemaphore acquired=VK_NULL_HANDLE,rendered=VK_NULL_HANDLE;
    VkFence fence=VK_NULL_HANDLE;
    bool work=false;
    std::string info;
#define FN(n) PFN_##n n=nullptr
    FN(vkGetInstanceProcAddr);FN(vkGetDeviceProcAddr);
    FN(vkCreateInstance);FN(vkEnumerateInstanceExtensionProperties);FN(vkDestroyInstance);
    FN(vkCreateAndroidSurfaceKHR);FN(vkDestroySurfaceKHR);FN(vkEnumeratePhysicalDevices);
    FN(vkGetPhysicalDeviceProperties);FN(vkGetPhysicalDeviceQueueFamilyProperties);
    FN(vkGetPhysicalDeviceSurfaceSupportKHR);FN(vkGetPhysicalDeviceSurfaceCapabilitiesKHR);
    FN(vkGetPhysicalDeviceSurfaceFormatsKHR);FN(vkEnumerateDeviceExtensionProperties);
    FN(vkCreateDevice);FN(vkDestroyDevice);FN(vkGetDeviceQueue);FN(vkDeviceWaitIdle);
    FN(vkCreateSwapchainKHR);FN(vkDestroySwapchainKHR);FN(vkGetSwapchainImagesKHR);
    FN(vkAcquireNextImageKHR);FN(vkQueuePresentKHR);FN(vkCreateCommandPool);FN(vkDestroyCommandPool);
    FN(vkAllocateCommandBuffers);FN(vkBeginCommandBuffer);FN(vkEndCommandBuffer);
    FN(vkCmdPipelineBarrier);FN(vkCmdClearColorImage);FN(vkQueueSubmit);
    FN(vkCreateSemaphore);FN(vkDestroySemaphore);FN(vkCreateFence);FN(vkDestroyFence);FN(vkWaitForFences);
#undef FN
    explicit Probe(ANativeWindow *w):window(w){}
    ~Probe(){
        if(device){
            if(work&&vkDeviceWaitIdle)vkDeviceWaitIdle(device);
            if(fence&&vkDestroyFence)vkDestroyFence(device,fence,nullptr);
            if(rendered&&vkDestroySemaphore)vkDestroySemaphore(device,rendered,nullptr);
            if(acquired&&vkDestroySemaphore)vkDestroySemaphore(device,acquired,nullptr);
            if(pool&&vkDestroyCommandPool)vkDestroyCommandPool(device,pool,nullptr);
            if(swapchain&&vkDestroySwapchainKHR)vkDestroySwapchainKHR(device,swapchain,nullptr);
            if(vkDestroyDevice)vkDestroyDevice(device,nullptr);
        }
        if(surface&&vkDestroySurfaceKHR)vkDestroySurfaceKHR(instance,surface,nullptr);
        if(instance&&vkDestroyInstance)vkDestroyInstance(instance,nullptr);
        if(loader)dlclose(loader);
        if(window)ANativeWindow_release(window);
    }
    std::string fail(const char *step,int code=0){
        return "Vulkan diagnostic: NOT PASSED\n"+info+"\nStage: "+step+"\nResult: "+std::to_string(code)+
            "\nOpenGL ES remains the gameplay backend. No game or save was modified.";
    }
    static bool has(const std::vector<VkExtensionProperties>& list,const char *name){
        for(const auto &p:list)if(!strcmp(p.extensionName,name))return true;
        return false;
    }
    std::string run(){
        if(!window)return fail("Android native window unavailable");
        loader=dlopen("libvulkan.so",RTLD_NOW|RTLD_LOCAL);
        if(!loader)return fail("Vulkan loader unavailable");
        vkGetInstanceProcAddr=reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(loader,"vkGetInstanceProcAddr"));
        if(!vkGetInstanceProcAddr)return fail("vkGetInstanceProcAddr");
#define INST(n) n=reinterpret_cast<PFN_##n>(vkGetInstanceProcAddr(instance,#n));if(!n)return fail(#n)
#define DEV(n) n=reinterpret_cast<PFN_##n>(vkGetDeviceProcAddr(device,#n));if(!n)return fail(#n)
#define CHECK(expr) do{VkResult result=(expr);if(result!=VK_SUCCESS)return fail(#expr,static_cast<int>(result));}while(0)
        INST(vkCreateInstance);INST(vkEnumerateInstanceExtensionProperties);
        uint32_t count=0;
        CHECK(vkEnumerateInstanceExtensionProperties(nullptr,&count,nullptr));
        if(count>4096)return fail("Invalid instance extension count");
        std::vector<VkExtensionProperties> exts(count);
        CHECK(vkEnumerateInstanceExtensionProperties(nullptr,&count,exts.data()));
        exts.resize(count);
        const char *instance_exts[]={VK_KHR_SURFACE_EXTENSION_NAME,VK_KHR_ANDROID_SURFACE_EXTENSION_NAME};
        for(auto name:instance_exts)if(!has(exts,name))return fail(name);
        VkApplicationInfo app{};app.sType=VK_STRUCTURE_TYPE_APPLICATION_INFO;app.pApplicationName="Open Emu Vulkan diagnostic";app.apiVersion=VK_API_VERSION_1_0;
        VkInstanceCreateInfo ci{};ci.sType=VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;ci.pApplicationInfo=&app;ci.enabledExtensionCount=2;ci.ppEnabledExtensionNames=instance_exts;
        CHECK(vkCreateInstance(&ci,nullptr,&instance));
        INST(vkDestroyInstance);INST(vkCreateAndroidSurfaceKHR);INST(vkDestroySurfaceKHR);
        INST(vkEnumeratePhysicalDevices);INST(vkGetPhysicalDeviceProperties);INST(vkGetPhysicalDeviceQueueFamilyProperties);
        INST(vkGetPhysicalDeviceSurfaceSupportKHR);INST(vkGetPhysicalDeviceSurfaceCapabilitiesKHR);
        INST(vkGetPhysicalDeviceSurfaceFormatsKHR);INST(vkEnumerateDeviceExtensionProperties);
        INST(vkCreateDevice);INST(vkGetDeviceProcAddr);
        VkAndroidSurfaceCreateInfoKHR sci{};sci.sType=VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR;sci.window=window;
        CHECK(vkCreateAndroidSurfaceKHR(instance,&sci,nullptr,&surface));
        CHECK(vkEnumeratePhysicalDevices(instance,&count,nullptr));
        if(!count||count>64)return fail("No usable physical device");
        std::vector<VkPhysicalDevice> devices(count);CHECK(vkEnumeratePhysicalDevices(instance,&count,devices.data()));devices.resize(count);
        uint32_t family=0;
        for(auto candidate:devices){
            uint32_t n=0;
            if(vkEnumerateDeviceExtensionProperties(candidate,nullptr,&n,nullptr)!=VK_SUCCESS||n>4096)continue;
            std::vector<VkExtensionProperties> dev_exts(n);
            if(vkEnumerateDeviceExtensionProperties(candidate,nullptr,&n,dev_exts.data())!=VK_SUCCESS)continue;
            dev_exts.resize(n);
            if(!has(dev_exts,VK_KHR_SWAPCHAIN_EXTENSION_NAME))continue;
            vkGetPhysicalDeviceQueueFamilyProperties(candidate,&n,nullptr);
            if(!n||n>256)continue;
            std::vector<VkQueueFamilyProperties> families(n);
            vkGetPhysicalDeviceQueueFamilyProperties(candidate,&n,families.data());
            for(uint32_t i=0;i<n;i++){
                VkBool32 present=VK_FALSE;
                if(families[i].queueCount&&(families[i].queueFlags&(VK_QUEUE_GRAPHICS_BIT|VK_QUEUE_COMPUTE_BIT))==(VK_QUEUE_GRAPHICS_BIT|VK_QUEUE_COMPUTE_BIT)&&
                   vkGetPhysicalDeviceSurfaceSupportKHR(candidate,i,surface,&present)==VK_SUCCESS&&present){
                    gpu=candidate;family=i;break;
                }
            }
            if(gpu)break;
        }
        if(!gpu)return fail("No shared graphics/compute/present queue with swapchain support");
        VkPhysicalDeviceProperties props{};vkGetPhysicalDeviceProperties(gpu,&props);
        info=std::string("GPU: ")+props.deviceName+"\nVulkan API: "+std::to_string(VK_VERSION_MAJOR(props.apiVersion))+"."+std::to_string(VK_VERSION_MINOR(props.apiVersion))+"."+std::to_string(VK_VERSION_PATCH(props.apiVersion))+
            "\nDriver version: "+std::to_string(props.driverVersion)+"\nVendor/device: "+std::to_string(props.vendorID)+"/"+std::to_string(props.deviceID)+
            "\nMax image dimension: "+std::to_string(props.limits.maxImageDimension2D)+"\nQueue family: "+std::to_string(family);
        VkSurfaceCapabilitiesKHR caps{};CHECK(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(gpu,surface,&caps));
        if(!(caps.supportedUsageFlags&VK_IMAGE_USAGE_TRANSFER_DST_BIT))return fail("Swapchain does not support transfer-destination images");
        CHECK(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu,surface,&count,nullptr));
        if(!count||count>256)return fail("No surface formats");
        std::vector<VkSurfaceFormatKHR> formats(count);CHECK(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu,surface,&count,formats.data()));formats.resize(count);
        VkSurfaceFormatKHR format{};bool found=false;
        for(auto candidate:formats){
            if(candidate.format==VK_FORMAT_UNDEFINED){format={VK_FORMAT_R8G8B8A8_UNORM,candidate.colorSpace};found=true;break;}
            if(candidate.format==VK_FORMAT_R8G8B8A8_UNORM||candidate.format==VK_FORMAT_B8G8R8A8_UNORM||
               candidate.format==VK_FORMAT_R8G8B8A8_SRGB||candidate.format==VK_FORMAT_B8G8R8A8_SRGB){format=candidate;found=true;break;}
        }
        if(!found)return fail("No supported RGBA/BGRA 8-bit swapchain format");
        VkExtent2D extent=caps.currentExtent;
        if(extent.width==UINT32_MAX){
            extent.width=oe_vk_probe::clamp(480,caps.minImageExtent.width,caps.maxImageExtent.width);
            extent.height=oe_vk_probe::clamp(272,caps.minImageExtent.height,caps.maxImageExtent.height);
        }
        if(!extent.width||!extent.height||extent.width>8192||extent.height>8192||!caps.supportedCompositeAlpha)return fail("Invalid surface extent or alpha mode");
        info+="\nSurface: "+std::to_string(extent.width)+" x "+std::to_string(extent.height)+"\nFormat: "+std::to_string(format.format);
        float priority=1.0f;
        VkDeviceQueueCreateInfo qci{};qci.sType=VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;qci.queueFamilyIndex=family;qci.queueCount=1;qci.pQueuePriorities=&priority;
        const char *device_exts[]={VK_KHR_SWAPCHAIN_EXTENSION_NAME};
        VkDeviceCreateInfo dci{};dci.sType=VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;dci.queueCreateInfoCount=1;dci.pQueueCreateInfos=&qci;dci.enabledExtensionCount=1;dci.ppEnabledExtensionNames=device_exts;
        CHECK(vkCreateDevice(gpu,&dci,nullptr,&device));
        DEV(vkDestroyDevice);DEV(vkGetDeviceQueue);DEV(vkDeviceWaitIdle);DEV(vkCreateSwapchainKHR);DEV(vkDestroySwapchainKHR);
        DEV(vkGetSwapchainImagesKHR);DEV(vkAcquireNextImageKHR);DEV(vkQueuePresentKHR);DEV(vkCreateCommandPool);DEV(vkDestroyCommandPool);
        DEV(vkAllocateCommandBuffers);DEV(vkBeginCommandBuffer);DEV(vkEndCommandBuffer);DEV(vkCmdPipelineBarrier);DEV(vkCmdClearColorImage);
        DEV(vkQueueSubmit);DEV(vkCreateSemaphore);DEV(vkDestroySemaphore);DEV(vkCreateFence);DEV(vkDestroyFence);DEV(vkWaitForFences);
        vkGetDeviceQueue(device,family,0,&queue);
        if(!queue)return fail("No logical graphics queue");
        VkSwapchainCreateInfoKHR sw{};sw.sType=VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;sw.surface=surface;
        sw.minImageCount=oe_vk_probe::image_count(caps.minImageCount,caps.maxImageCount);
        if(sw.minImageCount>16)return fail("Unreasonable swapchain image count");
        sw.imageFormat=format.format;sw.imageColorSpace=format.colorSpace;sw.imageExtent=extent;sw.imageArrayLayers=1;
        sw.imageUsage=VK_IMAGE_USAGE_TRANSFER_DST_BIT;sw.imageSharingMode=VK_SHARING_MODE_EXCLUSIVE;
        sw.preTransform=caps.currentTransform;sw.compositeAlpha=static_cast<VkCompositeAlphaFlagBitsKHR>(oe_vk_probe::lowest_bit(caps.supportedCompositeAlpha));
        sw.presentMode=VK_PRESENT_MODE_FIFO_KHR;sw.clipped=VK_TRUE;
        CHECK(vkCreateSwapchainKHR(device,&sw,nullptr,&swapchain));
        CHECK(vkGetSwapchainImagesKHR(device,swapchain,&count,nullptr));
        if(!count||count>32)return fail("Invalid swapchain images");
        std::vector<VkImage> images(count);CHECK(vkGetSwapchainImagesKHR(device,swapchain,&count,images.data()));
        VkSemaphoreCreateInfo si{};si.sType=VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
        CHECK(vkCreateSemaphore(device,&si,nullptr,&acquired));CHECK(vkCreateSemaphore(device,&si,nullptr,&rendered));
        VkFenceCreateInfo fi{};fi.sType=VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;CHECK(vkCreateFence(device,&fi,nullptr,&fence));
        VkCommandPoolCreateInfo pi{};pi.sType=VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;pi.queueFamilyIndex=family;
        CHECK(vkCreateCommandPool(device,&pi,nullptr,&pool));
        VkCommandBufferAllocateInfo ai{};ai.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;ai.commandPool=pool;ai.level=VK_COMMAND_BUFFER_LEVEL_PRIMARY;ai.commandBufferCount=1;
        VkCommandBuffer cmd=VK_NULL_HANDLE;CHECK(vkAllocateCommandBuffers(device,&ai,&cmd));
        uint32_t index=0;
        VkResult acquire=vkAcquireNextImageKHR(device,swapchain,5000000000ull,acquired,VK_NULL_HANDLE,&index);
        if(acquire!=VK_SUCCESS&&acquire!=VK_SUBOPTIMAL_KHR)return fail("Acquire swapchain image",acquire);
        if(index>=count)return fail("Invalid acquired image index");
        VkCommandBufferBeginInfo begin{};begin.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;begin.flags=VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        CHECK(vkBeginCommandBuffer(cmd,&begin));
        VkImageMemoryBarrier barrier{};barrier.sType=VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
        barrier.oldLayout=VK_IMAGE_LAYOUT_UNDEFINED;barrier.newLayout=VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;barrier.dstAccessMask=VK_ACCESS_TRANSFER_WRITE_BIT;
        barrier.srcQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;barrier.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        barrier.image=images[index];barrier.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,VK_PIPELINE_STAGE_TRANSFER_BIT,0,0,nullptr,0,nullptr,1,&barrier);
        VkClearColorValue color{};color.float32[0]=.16f;color.float32[1]=.42f;color.float32[2]=.70f;color.float32[3]=1.0f;
        vkCmdClearColorImage(cmd,images[index],VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,&color,1,&barrier.subresourceRange);
        barrier.oldLayout=VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;barrier.newLayout=VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
        barrier.srcAccessMask=VK_ACCESS_TRANSFER_WRITE_BIT;barrier.dstAccessMask=0;
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_TRANSFER_BIT,VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,0,0,nullptr,0,nullptr,1,&barrier);
        CHECK(vkEndCommandBuffer(cmd));
        VkPipelineStageFlags stage=VK_PIPELINE_STAGE_TRANSFER_BIT;
        VkSubmitInfo submit{};submit.sType=VK_STRUCTURE_TYPE_SUBMIT_INFO;submit.waitSemaphoreCount=1;submit.pWaitSemaphores=&acquired;submit.pWaitDstStageMask=&stage;
        submit.commandBufferCount=1;submit.pCommandBuffers=&cmd;submit.signalSemaphoreCount=1;submit.pSignalSemaphores=&rendered;
        auto start=std::chrono::steady_clock::now();
        CHECK(vkQueueSubmit(queue,1,&submit,fence));work=true;
        CHECK(vkWaitForFences(device,1,&fence,VK_TRUE,5000000000ull));
        VkPresentInfoKHR present{};present.sType=VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;present.waitSemaphoreCount=1;present.pWaitSemaphores=&rendered;
        present.swapchainCount=1;present.pSwapchains=&swapchain;present.pImageIndices=&index;
        VkResult res=vkQueuePresentKHR(queue,&present);
        if(res!=VK_SUCCESS&&res!=VK_SUBOPTIMAL_KHR)return fail("Queue presentation",res);
        CHECK(vkDeviceWaitIdle(device));work=false;
        auto ms=std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now()-start).count();
        return "Vulkan diagnostic: PASSED\n"+info+"\nSwapchain images: "+std::to_string(count)+
            "\nGPU clear, fence and queue presentation: successful\nSubmission through idle: "+std::to_string(ms)+
            " ms (one-shot diagnostic, not game FPS)\nPPSSPP Vulkan gameplay is not enabled. OpenGL ES remains the default.";
#undef INST
#undef DEV
#undef CHECK
    }
};
}
extern "C" JNIEXPORT jstring JNICALL Java_io_openemu_mobile_PspVulkanProbeActivity_nativeProbe(JNIEnv *env,jclass,jobject surface){
    Probe probe(surface?ANativeWindow_fromSurface(env,surface):nullptr);
    std::string result;
    try{result=probe.run();}catch(const std::exception &e){result=probe.fail(e.what());}catch(...){result=probe.fail("Unexpected native exception");}
    return env->NewStringUTF(result.c_str());
}
