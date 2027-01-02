import { defineConfig } from 'vitepress';

// GitHub Pages serves the project under /Grant/.
const BASE = '/Grant/';
const SITE_URL = 'https://brewkits.dev/Grant/';

// GitHub's heading ids, so that links such as `page.md#1-setup` work on GitHub and on this site.
const githubSlug = (heading: string): string =>
  heading
    .trim()
    .toLowerCase()
    .replace(/[^\p{L}\p{M}\p{N}\p{Pc}\- ]/gu, '')
    .replace(/ /g, '-');

const DESCRIPTION =
  'Permission management for Kotlin Multiplatform: Android, iOS and the browser, requested from a ViewModel.';

export default defineConfig({
  base: BASE,
  title: 'Grant',
  description: DESCRIPTION,
  lang: 'en-US',
  cleanUrls: true,
  // The API reference is static HTML copied into public/.
  ignoreDeadLinks: [/^\/api\//],

  head: [
    ['link', { rel: 'icon', type: 'image/svg+xml', href: `${BASE}assets/logo.svg` }],
    ['meta', { property: 'og:type', content: 'website' }],
    ['meta', { property: 'og:title', content: 'Grant: permissions for Kotlin Multiplatform' }],
    ['meta', { property: 'og:description', content: DESCRIPTION }],
    ['meta', { property: 'og:image', content: `${SITE_URL}assets/logo.png` }],
    ['meta', { name: 'theme-color', content: '#0EA5E9' }],
  ],

  sitemap: { hostname: SITE_URL },

  markdown: { anchor: { slugify: githubSlug } },

  themeConfig: {
    logo: '/assets/logo.svg',
    search: { provider: 'local' },

    nav: [
      { text: 'Guide', link: '/guide/getting-started/quick-start', activeMatch: '^/guide/' },
      { text: 'Permissions', link: '/guide/permissions' },
      { text: 'API (Dokka)', link: '/api/index.html', target: '_self' },
      {
        text: 'v3.1.0',
        items: [
          { text: 'Changelog', link: '/changelog' },
          { text: 'Migration Guide', link: '/guide/MIGRATION_GUIDE' },
          { text: 'Roadmap', link: '/roadmap' },
          { text: 'Support Policy', link: '/support' },
          { text: 'Maven Central', link: 'https://central.sonatype.com/artifact/dev.brewkits/grant-core' },
        ],
      },
      { text: 'BrewKits ↗', link: 'https://brewkits.dev/libraries/grant' },
    ],

    sidebar: [
      {
        text: 'Getting Started',
        items: [
          { text: 'Installation', link: '/guide/getting-started/installation' },
          { text: 'Quick Start', link: '/guide/getting-started/quick-start' },
          { text: 'Usage Guide', link: '/guide/usage' },
          { text: 'Demo App', link: '/guide/demo/DEMO_GUIDE' },
        ],
      },
      {
        text: 'Core',
        items: [
          { text: 'Supported Permissions', link: '/guide/permissions' },
          { text: 'Permission Mapping', link: '/guide/grant-core/GRANTS' },
          { text: 'KDoc Reference (Dokka)', link: '/api/index.html', target: '_self' },
          { text: 'Service Checking', link: '/guide/grant-core/SERVICES' },
          { text: 'Architecture', link: '/guide/grant-core/ARCHITECTURE' },
          { text: 'GrantStore', link: '/guide/architecture/grant-store' },
          { text: 'Best Practices', link: '/guide/BEST_PRACTICES' },
          { text: 'Manual Injection', link: '/guide/MANUAL_INJECTION' },
        ],
      },
      {
        text: 'iOS',
        items: [
          { text: 'Info.plist', link: '/guide/platform-specific/ios/info-plist' },
          { text: 'Info.plist Localization', link: '/guide/ios/INFO_PLIST_LOCALIZATION' },
          { text: 'Framework Linking', link: '/guide/ios/APPLE_FRAMEWORK_LINKING_ISSUE' },
          { text: 'Setup in Android Studio', link: '/guide/ios/IOS_SETUP_ANDROID_STUDIO' },
          { text: 'Simulator Limitations', link: '/guide/ios/SIMULATOR_LIMITATIONS' },
        ],
      },
      {
        text: 'Android',
        items: [
          { text: 'Transparent Activity', link: '/guide/grant-core/TRANSPARENT_ACTIVITY_GUIDE' },
          { text: 'Dead Clicks', link: '/guide/FIX_DEAD_CLICK_ANDROID' },
        ],
      },
      {
        text: 'Recipes',
        collapsed: true,
        items: [
          { text: 'Location with GPS Check', link: '/guide/recipes/location-permission-with-gps-check' },
          { text: 'Skip the Prompt When Granted', link: '/guide/recipes/skip-prompt-when-already-granted' },
          { text: 'Photo Picker Fallback', link: '/guide/recipes/photo-picker-fallback' },
          { text: 'iOS Limited Contacts', link: '/guide/recipes/ios-limited-contacts' },
          { text: 'USB Permission', link: '/guide/recipes/usb-permission' },
        ],
      },
      {
        text: 'Quality',
        items: [
          { text: 'Testing', link: '/guide/TESTING' },
          { text: 'Quality and Supply Chain', link: '/guide/quality' },
          { text: 'All Documents', link: '/guide/' },
        ],
      },
      {
        text: 'Releases & Upgrades',
        collapsed: true,
        items: [
          { text: 'Changelog', link: '/changelog' },
          { text: 'Migration Guide', link: '/guide/MIGRATION_GUIDE' },
          { text: 'Roadmap', link: '/roadmap' },
          { text: 'Support Policy', link: '/support' },
        ],
      },
    ],

    socialLinks: [{ icon: 'github', link: 'https://github.com/brewkits/Grant' }],
    outline: { level: [2, 3] },
    footer: {
      message: 'Part of <a href="https://brewkits.dev">BrewKits</a> · Apache-2.0 License',
      copyright: 'Copyright © 2026–2027 BrewKits',
    },
  },
});
