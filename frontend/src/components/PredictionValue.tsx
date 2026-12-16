export function PredictionValue({ value }: { value: string | number | null | undefined }) {
  return <span className="machine-value">Máy: {String(value ?? 'Không trích xuất được')}</span>;
}
