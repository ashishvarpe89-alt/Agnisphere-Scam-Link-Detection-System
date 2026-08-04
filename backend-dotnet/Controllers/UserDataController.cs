using Agnispere.Backend.Data;
using Agnispere.Backend.Models;
using Microsoft.AspNetCore.Mvc;

namespace Agnispere.Backend.Controllers;

[ApiController]
[Route("api")]
public sealed class UserDataController : ControllerBase
{
    private readonly UserDataRepository _repository;
    public UserDataController(UserDataRepository repository) => _repository = repository;

    [HttpPost("users")]
    public async Task<IActionResult> UpsertUser(UserUpsertRequest request, CancellationToken cancellationToken)
    {
        if (string.IsNullOrWhiteSpace(request.Id) || string.IsNullOrWhiteSpace(request.Name)) return BadRequest(new { ok = false, error = "User id and name are required." });
        await _repository.UpsertUserAsync(request, cancellationToken);
        return Ok(new { ok = true, user_id = request.Id });
    }

    [HttpPost("scans")]
    public async Task<IActionResult> CreateScan(ScanRecordRequest request, CancellationToken cancellationToken)
    {
        if (string.IsNullOrWhiteSpace(request.UserId) || string.IsNullOrWhiteSpace(request.Url)) return BadRequest(new { ok = false, error = "User id and URL are required." });
        await _repository.CreateScanAsync(request, cancellationToken);
        return Ok(new { ok = true });
    }

    [HttpPost("reports")]
    public async Task<IActionResult> CreateReport(ReportRecordRequest request, CancellationToken cancellationToken)
    {
        if (string.IsNullOrWhiteSpace(request.UserId) || string.IsNullOrWhiteSpace(request.Url)) return BadRequest(new { ok = false, error = "User id and URL are required." });
        await _repository.CreateReportAsync(request, cancellationToken);
        return Ok(new { ok = true });
    }
}
