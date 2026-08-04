namespace Agnispere.Backend.Models;

public sealed class NormalizedContact
{
    public required int OriginalIndex { get; init; }
    public required string Name { get; init; }
    public required string Phone { get; init; }
}
