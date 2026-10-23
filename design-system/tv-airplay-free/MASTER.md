# TV AirPlay Free — native TV interface

Scope: Android View/XML, API 29, television in landscape, D-pad first. No web UI or Compose runtime was added.

The ui-ux-pro-max design-system searches returned marketing/neumorphism recommendations that did not fit this TV receiver. They were not adopted or persisted as verified TV recommendations. This direction uses the skill's general accessibility/performance guidance instead. The explicit `keyboard focus modal` search did match visible focus indicators and unobscured focus; these informed the sheet controls.

- Background: `#0B131D`, static native gradient from `#102C38`.
- Cards: `#142333`; controls: `#20354A`; separators: `#385066`.
- Primary text: `#F2F7FC`; secondary: `#B8C9D9`; accent: `#65DBCF`; focus outline: `#9BF6E9`.
- System sans font and existing CJK fallback. No remote font download.
- Safe insets 20–32dp; normal actions at least 48dp high; 8dp spacing rhythm; radii 12dp for controls and 20dp for cards.
- Idle screen: compact top navigation, clear receiver name/status, network addresses, three connection steps, local service actions.
- Streaming: keep SurfaceView alive under an in-window sheet. D-pad/Enter/Down/Menu and touch alternatives; Back closes sheet; settings Back returns home.
- Sheet: preserve focus inside the controls, focus ring on every action, scroll smaller viewports, retain settings, pause auto-hide for dialogs, drag and touch exploration.
- No blur, animated wallpapers, continuous idle redraw or network image fetching. Debug output is optional. Native selector changes provide feedback without layout-scale animation.
- Only dark appearance is provided. Large-text and 720p emulator checks are recorded separately; no assertion of phone/tablet/real-box visual approval is made.

Actual emulator captures and assertions: `reports/receiver/ui/`. The streaming surface is deliberately blank in UI-only tests; these screenshots do not demonstrate Mac mirroring or audio.
