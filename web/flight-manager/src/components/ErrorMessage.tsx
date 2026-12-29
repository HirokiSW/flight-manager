interface ErrorMessageProps {
  message: string | null | undefined;
  details?: string[] | null;
}

export default function ErrorMessage({ message, details }: ErrorMessageProps) {
  if (!message) {
    return null;
  }

  return (
    <div className="error-message" role="alert">
      <p>{message}</p>
      {details && details.length > 0 && (
        <ul>
          {details.map((detail) => (
            <li key={detail}>{detail}</li>
          ))}
        </ul>
      )}
    </div>
  );
}
