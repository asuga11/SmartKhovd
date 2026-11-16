import { api } from './apiClient.js'

export const notificationService = {
  list: api.notifications,
  read: api.readNotification,
  readAll: api.readAllNotifications,
  preferences: api.notificationPreferences,
  savePreferences: api.saveNotificationPreferences,
}

export const notificationsChanged = () => window.dispatchEvent(new Event('notifications-changed'))
