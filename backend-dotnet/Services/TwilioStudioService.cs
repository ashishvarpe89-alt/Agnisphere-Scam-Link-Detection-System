using Agnispere.Backend.Models;
using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;

namespace Agnispere.Backend.Services;

public sealed class TwilioStudioService
{
    private readonly HttpClient _httpClient;

    public TwilioStudioService(HttpClient httpClient)
    {
        _httpClient = httpClient;
    }

    public async Task<CallExecutionResult> StartExecutionAsync(
        TwilioConfiguration configuration,
        NormalizedContact contact,
        string messageText,
        string userId,
        string userName,
        CancellationToken cancellationToken)
    {
        var credentials = Convert.ToBase64String(
            Encoding.ASCII.GetBytes($"{configuration.AccountSid}:{configuration.AuthToken}"));

        using var request = new HttpRequestMessage(
            HttpMethod.Post,
            $"https://studio.twilio.com/v2/Flows/{Uri.EscapeDataString(configuration.StudioFlowSid)}/Executions");

        request.Headers.Authorization = new AuthenticationHeaderValue("Basic", credentials);

        var parameters = JsonSerializer.Serialize(new
        {
            contact_name = contact.Name,
            message_text = messageText,
            user_id = userId,
            user_name = userName
        });

        request.Content = new FormUrlEncodedContent(new Dictionary<string, string>
        {
            ["To"] = contact.Phone,
            ["From"] = configuration.CallerNumber,
            ["Parameters"] = parameters
        });

        try
        {
            using var response = await _httpClient.SendAsync(request, cancellationToken);
            var content = await response.Content.ReadAsStringAsync(cancellationToken);

            if (!response.IsSuccessStatusCode)
            {
                return new CallExecutionResult
                {
                    Name = contact.Name,
                    Phone = contact.Phone,
                    Error = ExtractError(content) ?? $"Twilio returned HTTP {(int)response.StatusCode}."
                };
            }

            using var document = JsonDocument.Parse(content);
            var root = document.RootElement;

            return new CallExecutionResult
            {
                Name = contact.Name,
                Phone = contact.Phone,
                ExecutionSid = ReadString(root, "sid"),
                Status = ReadString(root, "status") ?? "started"
            };
        }
        catch (Exception ex)
        {
            return new CallExecutionResult
            {
                Name = contact.Name,
                Phone = contact.Phone,
                Error = ex.Message
            };
        }
    }

    private static string? ExtractError(string content)
    {
        try
        {
            using var document = JsonDocument.Parse(content);
            var root = document.RootElement;
            return ReadString(root, "message") ?? ReadString(root, "error");
        }
        catch
        {
            return string.IsNullOrWhiteSpace(content) ? null : content;
        }
    }

    private static string? ReadString(JsonElement root, string propertyName)
    {
        return root.TryGetProperty(propertyName, out var value) ? value.GetString() : null;
    }
}
