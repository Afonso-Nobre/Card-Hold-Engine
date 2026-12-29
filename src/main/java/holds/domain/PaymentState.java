package holds.domain;

public enum PaymentState {
    HOLD,
    EXPIRED,
    COMPLETED,
    CANCELLED,
    EARLYCANCEL;

    @Override
    public String toString() {
        return switch (this) {
            case HOLD -> "Hold";
            case EXPIRED -> "Expired";
            case COMPLETED -> "Completed";
            case CANCELLED -> "Cancelled";
            case EARLYCANCEL -> "EarlyCancel";
        };
    }
}
