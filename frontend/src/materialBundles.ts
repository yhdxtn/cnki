export type BundleSource = { id: string; name: string; text: string }
export type BundleContent = { title: string; draft: string; sources: BundleSource[] }
export type MaterialBundle = { revision: number; content: BundleContent; updatedAt: string | null }
