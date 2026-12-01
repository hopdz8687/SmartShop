export function getProductGalleryImages(product) {
  if (!product) {
    return { galleryImages: [], primaryImageUrl: null }
  }

  const productName = product.name || 'Sản phẩm'
  const rawLegacy = (product.images || [])
    .filter((img) => Boolean(img?.imageUrl))
    .map((img) => ({
      key: `legacy-${img.id}`,
      url: img.imageUrl,
      alt: img.altText || productName,
      isPrimary: Boolean(img.isPrimary),
    }))

  const rawMedia = (product.mediaImages || [])
    .filter((img) => Boolean(img?.url))
    .map((img) => ({
      key: `media-${img.mediaId}`,
      url: img.url,
      alt: img.originalFilename || productName,
      isPrimary: Boolean(img.isPrimary),
    }))

  const byUrl = new Map()
  for (const item of [...rawMedia, ...rawLegacy]) {
    const existing = byUrl.get(item.url)
    if (!existing || (!existing.isPrimary && item.isPrimary)) {
      byUrl.set(item.url, item)
    }
  }

  const galleryImages = Array.from(byUrl.values()).sort((a, b) => {
    if (a.isPrimary === b.isPrimary) return 0
    return a.isPrimary ? -1 : 1
  })

  const primaryImageUrl =
    galleryImages.find((img) => img.isPrimary)?.url ||
    galleryImages[0]?.url ||
    null

  return { galleryImages, primaryImageUrl }
}
