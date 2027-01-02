export const RECENT_SPENDING_LIMIT = 10;
export const SPENDING_LIST_WIDTH = 720;
export const SPENDING_HEADER_ACTIONS = [
  { route: '/modals/spending-explorer', icon: 'funnel-outline', label: 'Explorer' },
  { route: '/modals/export-pdf', icon: 'document-text-outline', label: 'Export PDF' },
  { route: '/modals/settings', icon: 'settings-outline', label: 'Settings' },
] as const;
