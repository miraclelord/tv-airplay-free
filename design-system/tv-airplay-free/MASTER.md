# TV AirPlay Free — native TV interface (Cinema Minimal)

Scope: Android View/XML, API 29, television in landscape, D-pad first. No web UI or Compose runtime was added.

The ui-ux-pro-max design-system searches returned marketing/neumorphism recommendations that did not fit this TV receiver. They were not adopted or persisted as verified TV recommendations. This direction uses the skill's general accessibility/performance guidance instead. The explicit `keyboard focus modal` search did match visible focus indicators and unobscured focus; these informed the sheet controls and Master-Detail settings.

- Background: `#090C11`, static native radial glow from `#152130` to `#06080B`.
- Cards: `#121720` (`#10151E` step cards); controls: `#161C26` / `#1B2230`; separators: `#283242`.
- Primary text: `#F4F7FB`; secondary: `#9AA8BA`; tertiary: `#78879A`; accent: `#6BB4FF`; focus outline: `2dp` `#FFFFFF`.
- System sans font and existing CJK fallback. No remote font download.
- Safe insets 20–32dp; normal actions at least 48dp high (`44dp` inside compact drawer); 8–12dp spacing rhythm; radii 12dp for controls, 14–22dp for cards, 999dp for top pills/badges.
- Idle screen: compact segmented top navigation, centered Cinema Hero receiver name/status/IP pill, three concise connection steps, centered local service utility bar (toggling Start/Stop visibility).
- Settings: two-column Master-Detail layout (left category rail + right detail cards) across 1080p, 720p, and 1.3x large-text.
- Streaming: keep SurfaceView alive under an in-window sheet (`#EC0D1118`). D-pad/Enter/Down/Menu and touch alternatives; Back closes sheet; settings Back returns home.
- Sheet: preserve focus inside the controls, focus ring on every action, scroll smaller viewports, retain settings, pause auto-hide for dialogs, drag and touch exploration.
- No blur, animated wallpapers, continuous idle redraw or network image fetching. Debug output is optional. Native selector changes provide feedback without layout-scale animation.
- Only dark appearance is provided. Large-text and 720p emulator checks are recorded separately; no assertion of phone/tablet/real-box visual approval is made.

Actual emulator captures and assertions: `reports/receiver/ui/`. The streaming surface is deliberately blank in UI-only tests; these screenshots do not demonstrate Mac mirroring or audio.
