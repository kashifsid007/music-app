import {defineConfig,devices} from '@playwright/test';
export default defineConfig({testDir:'./tests/browser',fullyParallel:false,use:{baseURL:'http://127.0.0.1:4173',...devices['iPhone 13'],defaultBrowserType:'chromium'},webServer:{command:'npm start',url:'http://127.0.0.1:4173',reuseExistingServer:!process.env.CI},reporter:'list'});
