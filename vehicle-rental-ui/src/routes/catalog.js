import { matchPath } from 'react-router-dom'

export const homes = { CUSTOMER: '/vehicles', ADMIN: '/admin', STAFF: '/staff' }

export const destinations = {
  CUSTOMER: {
    home: '/', login: '/login', register: '/register', vehicles: '/vehicles',
    bookings: '/my-bookings', notifications: '/notifications', profile: '/profile',
  },
  ADMIN: {
    notifications: '/notifications',
    overview: '/admin', vehicles: '/admin/vehicles', bookings: '/admin/bookings',
    customers: '/admin/users', reports: '/admin/reports',
  },
  STAFF: {
    notifications: '/notifications',
    overview: '/staff', pickups: '/staff/pickups', rentals: '/staff/rentals', availability: '/staff/vehicles',
  },
}

// Each tuple contains the path, page title and parent navigation item.
export const sections = {
  CUSTOMER: [
    ['/vehicles', 'Vehicles', 'vehicles'],
    ['/vehicles/:vehicleId', 'Vehicle Details', 'vehicles'],
    ['/booking/:vehicleId', 'Booking Review', 'vehicles'],
    ['/payment/:bookingId', 'Booking Payment', 'bookings'],
    ['/booking-confirmation/:bookingId', 'Booking Confirmation', 'bookings'],
    ['/my-bookings', 'My Bookings', 'bookings'],
    ['/my-bookings/:bookingId', 'Booking Details', 'bookings'],
    ['/my-bookings/:bookingId/invoice', 'Invoice', 'bookings'],
    ['/my-bookings/:bookingId/feedback', 'Customer Feedback', 'bookings'],
    ['/profile', 'My Profile', 'profile'],
  ],
  ADMIN: [
    ['/admin', 'Overview', 'overview'],
    ['/admin/vehicles', 'Vehicles', 'vehicles'],
    ['/admin/vehicles/new', 'Add Vehicle', 'vehicles'],
    ['/admin/vehicles/:vehicleId/edit', 'Edit Vehicle', 'vehicles'],
    ['/admin/bookings', 'Bookings', 'bookings'],
    ['/admin/bookings/:bookingId', 'Booking Details', 'bookings'],
    ['/admin/users', 'Customer Lookup', 'customers'],
    ['/admin/reports', 'Reports', 'reports'],
  ],
  STAFF: [
    ['/staff', 'Overview', 'overview'],
    ['/staff/pickups', 'Upcoming Pickups', 'pickups'],
    ['/staff/rentals', 'Active Rentals', 'rentals'],
    ['/staff/pickups/:bookingId', 'Pickup Details', 'pickups'],
    ['/staff/rentals/:bookingId/return', 'Return Details', 'rentals'],
    ['/staff/vehicles', 'Vehicle Availability', 'availability'],
  ],
  SHARED: [['/notifications', 'Notifications', 'notifications']],
}

export function findPage(path, section) {
  if (typeof path !== 'string' || !/^\/[a-z0-9/-]+$/.test(path) || path.includes('//')) return null
  return sections[section].find(([pattern]) => {
    const match = matchPath(pattern, path)
    return match && Object.values(match.params).every(id => /^[1-9]\d*$/.test(id))
  })
}

export function permittedDestination(path, role) {
  if (!Object.hasOwn(homes, role)) return null
  return findPage(path, role) || findPage(path, 'SHARED') ? path : null
}
