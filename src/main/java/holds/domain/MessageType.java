package holds.domain;

public enum MessageType {
    HOLD,
    CHARGE,
    CANCEL;

    @Override
    public String toString() {
        return switch (this) {
            case HOLD -> "Hold";
            case CHARGE -> "Charge";
            case CANCEL -> "Cancel";
        };
    }
}
