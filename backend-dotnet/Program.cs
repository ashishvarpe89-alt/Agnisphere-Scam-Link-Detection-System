using Agnispere.Backend.Data;
using Agnispere.Backend.Services;
using System.Text.Json;

var builder = WebApplication.CreateBuilder(args);

builder.Configuration.AddEnvironmentVariables();

builder.Services
    .AddControllers()
    .AddJsonOptions(options =>
    {
        options.JsonSerializerOptions.PropertyNamingPolicy = JsonNamingPolicy.SnakeCaseLower;
    });

builder.Services.AddHttpClient<TwilioStudioService>();
builder.Services.AddSingleton<SqlConnectionFactory>();
builder.Services.AddScoped<EmergencyCampaignRepository>();
builder.Services.AddScoped<EmergencyCampaignService>();
builder.Services.AddScoped<UserDataRepository>();

var app = builder.Build();

app.MapGet("/", () => Results.Ok(new
{
    ok = true,
    service = "agnispere-aspnetcore-call-server",
    message = "Backend is running. Open /health to check configuration."
}));
app.MapControllers();

app.Run();


