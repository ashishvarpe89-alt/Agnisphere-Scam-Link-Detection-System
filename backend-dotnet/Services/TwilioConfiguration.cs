namespace Agnispere.Backend.Services;

public sealed class TwilioConfiguration
{
    public required string AccountSid { get; init; }
    public required string AuthToken { get; init; }
    public required string StudioFlowSid { get; init; }
    public required string CallerNumber { get; init; }
    public IReadOnlyList<string> MissingKeys { get; init; } = [];

    public bool IsComplete => MissingKeys.Count == 0;
}
