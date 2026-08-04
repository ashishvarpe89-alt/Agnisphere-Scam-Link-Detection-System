using Agnispere.Backend.Models;
using Agnispere.Backend.Services;
using Microsoft.AspNetCore.Mvc;

namespace Agnispere.Backend.Controllers;

[ApiController]
[Route("api/emergency")]
public sealed class EmergencyController : ControllerBase
{
    private readonly EmergencyCampaignService _campaignService;

    public EmergencyController(EmergencyCampaignService campaignService)
    {
        _campaignService = campaignService;
    }

    [HttpPost("call-all")]
    public async Task<ActionResult<EmergencyCallResponse>> CallAll(
        [FromBody] EmergencyCallRequest request,
        CancellationToken cancellationToken)
    {
        var response = await _campaignService.CallAllAsync(request, cancellationToken);

        if (response.Ok)
        {
            return Ok(response);
        }

        if (response.MissingEnv.Count > 0)
        {
            return StatusCode(StatusCodes.Status500InternalServerError, response);
        }

        return BadRequest(response);
    }
}
