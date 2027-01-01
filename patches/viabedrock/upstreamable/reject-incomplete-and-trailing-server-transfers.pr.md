## Suggested verification

Compare a complete transfer with a truncated transfer and one with trailing data. Only the complete request can replace the connection. Check that Cancel still works and that the next connection uses its own settings.

## Local regression coverage

`TransferPacketTest`, `BedrockTransferScreenTest`
