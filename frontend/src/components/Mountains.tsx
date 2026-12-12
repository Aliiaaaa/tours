// Силуэт гор поверх цветного фона — «обложка» тура, пока нет фотографий
export function Mountains({ height }: { height: number }) {
  const h = height;
  return (
    <svg viewBox={`0 0 400 ${h}`} preserveAspectRatio="xMidYMax slice" aria-hidden="true">
      <path d={`M0 ${h} L0 ${h * 0.6} L70 ${h * 0.4} L130 ${h * 0.55} L215 ${h * 0.23} L300 ${h * 0.53} L345 ${h * 0.42} L400 ${h * 0.55} L400 ${h}Z`} fill="rgba(255,255,255,0.16)" />
      <path d={`M0 ${h} L0 ${h * 0.77} L110 ${h * 0.57} L190 ${h * 0.74} L275 ${h * 0.53} L400 ${h * 0.79} L400 ${h}Z`} fill="rgba(0,0,0,0.2)" />
    </svg>
  );
}
