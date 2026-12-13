export interface ConnectHubRuntimeConfig {
  apiBaseUrl?: string;
  webSocketUrl?: string;
}

declare global {
  interface Window {
    connectHubConfig?: ConnectHubRuntimeConfig;
  }
}

export function apiBaseUrl(): string {
  return (window.connectHubConfig?.apiBaseUrl ?? '').replace(/\/$/, '');
}

export function webSocketUrl(): string | null {
  const configured = window.connectHubConfig?.webSocketUrl?.trim();
  return configured || null;
}
