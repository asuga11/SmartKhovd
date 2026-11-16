import { Children, cloneElement, isValidElement } from 'react'

const isControl = child => isValidElement(child) && ['input', 'select', 'textarea'].includes(child.type)
export function findFieldControl(children) {
  for (const child of Children.toArray(children)) {
    if (isControl(child)) return child
    if (isValidElement(child) && (typeof child.type === 'string' || typeof child.type === 'symbol')) {
      const nested = findFieldControl(child.props.children)
      if (nested) return nested
    }
  }
  return null
}

export function connectFieldControl(children, attributes) {
  let connected = false
  const connect = nodes => Children.map(nodes, child => {
    if (connected || !isValidElement(child)) return child
    if (isControl(child)) {
      connected = true
      return cloneElement(child, {
        ...attributes,
        id: child.props.id || attributes.id,
        required: child.props.required || attributes.required || undefined,
        disabled: child.props.disabled || attributes.disabled || undefined,
        'aria-invalid': attributes['aria-invalid'] || child.props['aria-invalid'],
        'aria-describedby': [child.props['aria-describedby'], attributes['aria-describedby']].filter(Boolean).join(' ') || undefined,
      })
    }
    return typeof child.type === 'string' || typeof child.type === 'symbol'
      ? cloneElement(child, {}, connect(child.props.children)) : child
  })
  return connect(children)
}
