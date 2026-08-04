using Agnispere.Backend.Data;
using Agnispere.Backend.Models;
using Agnispere.Backend.Services;
using Microsoft.AspNetCore.Mvc;

namespace Agnispere.Backend.Controllers;

[ApiController]
[Route("health")]
public sealed class HealthController : ControllerBase
{
    private readonly EmergencyCampaignService _campaignService;
    private readonly EmergencyCampaignRepository _repository;

    public HealthController(
        EmergencyCampaignService campaignService,
        EmergencyCampaignRepository repository)
    {
        _campaignService = campaignService;
        _repository = repository;
    }

    [HttpGet]
    public async Task<ActionResult<HealthResponse>> Get(CancellationToken cancellationToken)
    {
        var twilioConfiguration = _campaignService.ReadTwilioConfiguration();
        var databaseOk = await _repository.CanConnectAsync(cancellationToken);

        return Ok(new HealthResponse
        {
            Ok = twilioConfiguration.IsComplete && databaseOk,
            Service = "agnispere-aspnetcore-call-server",
            MissingEnv = twilioConfiguration.MissingKeys,
            DatabaseOk = databaseOk
        });
    }
}
