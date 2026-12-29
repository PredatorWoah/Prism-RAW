# Portrait Studio

Open a shot in Prism Gallery, select **More > Portrait Studio**, then choose **Download model**. The download is optional. **Remove model** removes only Prism’s local weights. Closing the viewer during a transfer cancels it. The shared runtime is managed by Google Play services.

Choose **Portrait** on the camera to use face-priority autofocus on supported lenses. The 35, 50 and 85 mm buttons request equivalent framing using available optics and digital crop. Tap the subject and set a virtual aperture from f/1.4 to f/16. Portrait requests one RAW exposure. With the model installed, Prism develops a companion JPEG after saving the DNG. Without it, the DNG can be developed later in Portrait Studio.

**Bokeh** opens for a DNG or paired shot. Tap to move the focal plane. Select Circular, Cat's-Eye, Biotar Swirl or Planar. **Save JPEG copy** writes a new image in DCIM/Camera. The editor shows the entire RAW crop even if the capture used digital zoom. **Photo** shows the sharp preview. **Depth** shows nearer areas brighter. **Plane** highlights the selected range in mint. JPEG-only shots support depth inspection.

The Vulkan pass integrates scene-linear half-float pixels after demosaic and before tone mapping or film simulation. The aperture controls an estimated blur radius based on relative inverse depth. It is not a physical distance measurement. The preview uses a 960-pixel long edge. JPEG development uses up to 4096 pixels on the long edge to bound memory on high-resolution sensors. No model or depth map is embedded in the JPEG. The DNG is read only.

## Runtime and attribution

Prism uses [MiDaS v2.1 Small](https://github.com/isl-org/MiDaS) with the [FP16 LiteRT conversion by mlboydaisuke](https://huggingface.co/mlboydaisuke/midas-small-litert/tree/98eddde95518188a532141fb2ff147a9ccdb293e) under the [MIT license](https://github.com/isl-org/MiDaS/blob/master/LICENSE). The app fetches the weights directly from Hugging Face, checks the size and SHA-256, and stores them outside Android backups. The APK contains no model weights.

The [Google Play services runtime](https://ai.google.dev/edge/litert/android/play_services) handles on-device inference. It can fetch runtime components and report diagnostics to Google. Prism sends no image data to the model host. Devices without compatible Play services cannot run this preview. The GPU delegate is preferred, with CPU fallback if GPU initialization or inference fails.

The input is the display-oriented RAW render or gallery preview, resized to 256 by 256 RGB and normalized with ImageNet channel statistics. A joint bilateral filter uses the original preview as a guide for a relative depth map up to 960 pixels on the long side. Hair, glass, low light, reflections and small objects can cause depth errors. Depth estimation alone does not apply optical blur.
