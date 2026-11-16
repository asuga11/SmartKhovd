export const WORKSPACE_FEATURES = ['JOBS', 'REQUESTS', 'DEPARTMENTS', 'MEMBERS', 'REPORTS', 'MEETINGS']
export const hasFeature = (codes, feature) => !Array.isArray(codes) || codes.includes(feature)

export const toggleFeature = (codes, feature, checked) => {
  const selected = new Set(codes)
  if (checked) {
    selected.add(feature)
  } else {
    selected.delete(feature)
  }
  return [...selected]
}
