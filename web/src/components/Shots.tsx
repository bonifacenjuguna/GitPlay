/* eslint-disable @next/next/no-img-element */
export default function Shots({ id, shots, onRemove }: { id: string; shots?: number[]; onRemove?: (n: number) => void }) {
  if (!shots) return null;
  return (
    <div className="shots">
      {shots.map((n) => (
        <figure key={n}>
          <a href={`/api/feedback/${id}/image/${n}`} target="_blank" rel="noreferrer">
            <img src={`/api/feedback/${id}/image/${n}`} alt={`Screenshot ${n}`} loading="lazy" />
          </a>
          {onRemove && <button type="button" onClick={() => onRemove(n)}>Remove</button>}
        </figure>
      ))}
    </div>
  );
}
