using Agnispere.Backend.Data;
using Agnispere.Backend.Models;
using System.Text.RegularExpressions;

namespace Agnispere.Backend.Services;

public sealed partial class EmergencyCampaignService
{
    private readonly IConfiguration _configuration;
    private readonly TwilioStudioService _twilioStudioService;
    private readonly EmergencyCampaignRepository _repository;

    public EmergencyCampaignService(
        IConfiguration configuration,
        TwilioStudioService twilioStudioService,
        EmergencyCampaignRepository repository)
    {
        _configuration = configuration;
        _twilioStudioService = twilioStudioService;
        _repository = repository;
    }

    public TwilioConfiguration ReadTwilioConfiguration()
    {
        return TwilioConfigurationReader.Read(_configuration);
    }

    public async Task<EmergencyCallResponse> CallAllAsync(
        EmergencyCallRequest request,
        CancellationToken cancellationToken)
    {
        var twilioConfiguration = ReadTwilioConfiguration();
        if (!twilioConfiguration.IsComplete)
        {
            return new EmergencyCallResponse
            {
                Ok = false,
                Error = "Server is missing Twilio configuration.",
                MissingEnv = twilioConfiguration.MissingKeys
            };
        }

        var contacts = request.Contacts ?? [];
        if (contacts.Count == 0)
        {
            return new EmergencyCallResponse
            {
                Ok = false,
                Error = "No contacts were provided."
            };
        }

        var normalizedContacts = NormalizeContacts(contacts);
        if (normalizedContacts.Count == 0)
        {
            return new EmergencyCallResponse
            {
                Ok = false,
                Error = "No valid contact numbers were found."
            };
        }

        var messageText = (request.MessageText ?? "").Trim();
        var userId = string.IsNullOrWhiteSpace(request.UserId) ? "unknown" : request.UserId.Trim();
        var userName = string.IsNullOrWhiteSpace(request.UserName) ? "unknown" : request.UserName.Trim();
        var campaignCode = $"agnispere-{DateTimeOffset.UtcNow.ToUnixTimeMilliseconds()}";

        var campaignId = await _repository.CreateCampaignAsync(
            campaignCode,
            userId,
            userName,
            messageText,
            contacts.Count,
            normalizedContacts.Count,
            cancellationToken);

        var callTasks = normalizedContacts.Select(contact =>
            _twilioStudioService.StartExecutionAsync(
                twilioConfiguration,
                contact,
                messageText,
                userId,
                userName,
                cancellationToken));

        var results = await Task.WhenAll(callTasks);
        var executions = results.Where(result => string.IsNullOrWhiteSpace(result.Error)).ToArray();
        var failures = results.Where(result => !string.IsNullOrWhiteSpace(result.Error)).ToArray();

        await _repository.SaveCallResultsAsync(campaignId, executions, failures, cancellationToken);

        return new EmergencyCallResponse
        {
            Ok = failures.Length == 0,
            CampaignId = campaignCode,
            FlowSid = twilioConfiguration.StudioFlowSid,
            RequestedContacts = contacts.Count,
            ValidContacts = normalizedContacts.Count,
            StartedCalls = executions.Length,
            FailedCalls = failures.Length,
            Executions = executions,
            Failures = failures
        };
    }

    private static List<NormalizedContact> NormalizeContacts(IReadOnlyList<EmergencyContactRequest> contacts)
    {
        var normalizedContacts = new List<NormalizedContact>();

        for (var i = 0; i < contacts.Count; i++)
        {
            var contact = contacts[i];
            var phone = SanitizePhone(contact.Phone ?? contact.Number ?? "");

            if (!IsValidPhone(phone))
            {
                continue;
            }

            normalizedContacts.Add(new NormalizedContact
            {
                OriginalIndex = i,
                Name = string.IsNullOrWhiteSpace(contact.Name) ? $"Contact {i + 1}" : contact.Name.Trim(),
                Phone = phone
            });
        }

        return normalizedContacts;
    }

    private static string SanitizePhone(string phone)
    {
        if (string.IsNullOrWhiteSpace(phone))
        {
            return "";
        }

        var trimmed = phone.Trim();
        var hasPlus = trimmed.StartsWith('+');
        var digits = new string(trimmed.Where(char.IsDigit).ToArray());
        return hasPlus ? $"+{digits}" : digits;
    }

    private static bool IsValidPhone(string phone)
    {
        return PhoneRegex().IsMatch(phone);
    }

    [GeneratedRegex(@"^\+?[0-9]{10,15}$")]
    private static partial Regex PhoneRegex();
}
