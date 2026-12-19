// Thrown when the backend rejects a request. Carries the HTTP status and,
// for validation failures, a { field: message } map from the response body.
// Status 0 means the server could not be reached at all.
export class ApiError extends Error {
  constructor(status, message, fieldErrors = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}
