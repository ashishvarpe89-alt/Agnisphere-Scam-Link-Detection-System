namespace Agnispere.Backend.Models;

public sealed class UserUpsertRequest
{
    public string Id { get; set; } = "";
    public string Name { get; set; } = "";
    public string? Email { get; set; }
    public string AccountType { get; set; } = "Guest";
}
