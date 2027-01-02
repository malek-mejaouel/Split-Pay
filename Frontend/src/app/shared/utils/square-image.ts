/**
 * Crops an image to a centred square and shrinks it, so an avatar always fills its circle and stays
 * small enough for `localStorage`. Portraits keep more of the top, where the face usually is.
 */
export async function squareImage(file: File, size = 320): Promise<string> {
  const image = await createImageBitmap(file);
  try {
    const side = Math.min(image.width, image.height);
    const canvas = document.createElement('canvas');
    canvas.width = size;
    canvas.height = size;
    const context = canvas.getContext('2d');
    if (!context) {
      throw new Error('Canvas is not available');
    }
    context.drawImage(
      image,
      (image.width - side) / 2,
      (image.height - side) / 4,
      side,
      side,
      0,
      0,
      size,
      size,
    );
    return canvas.toDataURL('image/webp', 0.88);
  } finally {
    image.close();
  }
}
